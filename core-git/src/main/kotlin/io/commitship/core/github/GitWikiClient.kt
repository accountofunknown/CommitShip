package io.commitship.core.github

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.Inflater

data class WikiPageItem(
    val filename: String,
    val title: String,
    val content: String,
    val blobSha: String,
)

data class WikiSnapshot(
    val headCommitSha: String,
    val branchRef: String,
    val pages: List<WikiPageItem>,
    val treeEntries: List<GitWikiClient.GitTreeEntry> = emptyList(),
)

/**
 * Pure-JVM Git Smart HTTP v1 client for GitHub Repository Wikis
 * (`https://github.com/<owner>/<repo>.wiki.git`).
 * Supports listing, reading, creating, and editing Markdown wiki pages with zero JGit dependency,
 * while preserving all non-Markdown files, images, subfolders, and original Git modes in the root tree.
 */
class GitWikiClient(
    private val tokenProvider: () -> String?,
    httpClient: OkHttpClient = GitHubApiClient.defaultClient(),
    private val apiBaseUrlProvider: () -> String = { GitHubApiClient.BASE_URL },
) {
    internal data class RawGitObject(val type: Int, val data: ByteArray)
    data class GitTreeEntry(val mode: String, val name: String, val shaHex: String)

    internal val webHost: String
        get() = GitHubApiClient.webHostFromApiBaseUrl(apiBaseUrlProvider())

    internal fun wikiBaseUrl(owner: String, repo: String): String =
        "https://$webHost/$owner/$repo.wiki.git"

    private val client = httpClient.newBuilder()
        .addNetworkInterceptor { chain ->
            val u = chain.request().url
            val expectedHost = webHost
            if (!u.scheme.equals("https", true) || !u.host.equals(expectedHost, true)) {
                throw SecurityException("GitWikiClient restricted strictly to https://$expectedHost")
            }
            chain.proceed(chain.request())
        }
        .build()

    private fun authHeader(): String {
        val token = tokenProvider()?.trim().orEmpty()
        return Credentials.basic("x-access-token", token)
    }

    suspend fun loadWiki(owner: String, repo: String): WikiSnapshot = withContext(Dispatchers.IO) {
        val base = wikiBaseUrl(owner, repo)
        val refsReq = Request.Builder()
            .url("$base/info/refs?service=git-upload-pack")
            .header("Authorization", authHeader())
            .header("User-Agent", "git/2.45.0 CommitShip")
            .get()
            .build()
        val (headSha, branchRef) = client.newCall(refsReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Wiki unavailable (HTTP ${resp.code}). Initialize Wiki on GitHub first.")
            }
            parseUploadPackHeadRef(resp.body?.bytes() ?: ByteArray(0))
        }
        if (headSha.isBlank()) {
            return@withContext WikiSnapshot("", branchRef, emptyList(), emptyList())
        }

        val bodyBytes = (pktLine("want $headSha\n") + "0000" + pktLine("done\n")).toByteArray(Charsets.US_ASCII)
        val packReq = Request.Builder()
            .url("$base/git-upload-pack")
            .header("Authorization", authHeader())
            .header("Content-Type", "application/x-git-upload-pack-request")
            .header("Accept", "application/x-git-upload-pack-result")
            .header("User-Agent", "git/2.45.0 CommitShip")
            .post(bodyBytes.toRequestBody("application/x-git-upload-pack-request".toMediaType()))
            .build()
        val packRaw = client.newCall(packReq).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Wiki fetch failed (HTTP ${resp.code})")
            resp.body?.bytes() ?: ByteArray(0)
        }
        val packStart = indexOfPackHeader(packRaw)
        if (packStart < 0) return@withContext WikiSnapshot(headSha, branchRef, emptyList(), emptyList())
        val objects = parsePackfile(packRaw.copyOfRange(packStart, packRaw.size))
        val commitObj = objects[headSha] ?: return@withContext WikiSnapshot(headSha, branchRef, emptyList(), emptyList())
        val treeSha = parseCommitTreeSha(commitObj.data)
        val treeObj = objects[treeSha] ?: return@withContext WikiSnapshot(headSha, branchRef, emptyList(), emptyList())
        val entries = parseTreeEntries(treeObj.data)
        val pages = entries
            .filter { it.mode != "40000" && (it.name.endsWith(".md", ignoreCase = true) || it.name.endsWith(".markdown", ignoreCase = true)) }
            .mapNotNull { entry ->
                val blob = objects[entry.shaHex] ?: return@mapNotNull null
                WikiPageItem(
                    filename = entry.name,
                    title = entry.name.substringBeforeLast('.').replace('-', ' '),
                    content = String(blob.data, Charsets.UTF_8),
                    blobSha = entry.shaHex,
                )
            }
            .sortedBy { if (it.filename.equals("Home.md", true)) "" else it.filename.lowercase() }
        WikiSnapshot(
            headCommitSha = headSha,
            branchRef = branchRef,
            pages = pages,
            treeEntries = entries,
        )
    }

    suspend fun saveWikiPage(
        owner: String,
        repo: String,
        snapshot: WikiSnapshot,
        filename: String,
        newContent: String,
        commitMessage: String,
        authorName: String,
        authorEmail: String,
    ): String = withContext(Dispatchers.IO) {
        val cleanFile = filename.trim().let {
            if (it.endsWith(".md", true) || it.endsWith(".markdown", true)) it else "$it.md"
        }
        val newBlobBytes = newContent.toByteArray(Charsets.UTF_8)
        val newBlobSha = gitObjectSha("blob", newBlobBytes)

        val entries = buildUpdatedTreeEntries(snapshot, cleanFile, newBlobSha)
        val treeBytes = buildTreeBytes(entries)
        val treeSha = gitObjectSha("tree", treeBytes)
        val epochSec = System.currentTimeMillis() / 1000L
        val commitText = buildString {
            append("tree ").append(treeSha).append('\n')
            if (snapshot.headCommitSha.isNotBlank()) {
                append("parent ").append(snapshot.headCommitSha).append('\n')
            }
            append("author ").append(authorName).append(" <").append(authorEmail).append("> ").append(epochSec).append(" +0000\n")
            append("committer ").append(authorName).append(" <").append(authorEmail).append("> ").append(epochSec).append(" +0000\n\n")
            append(commitMessage.trim().ifBlank { "Update $cleanFile" }).append('\n')
        }
        val commitBytes = commitText.toByteArray(Charsets.UTF_8)
        val commitSha = gitObjectSha("commit", commitBytes)

        val pack = buildPackfile(
            listOf(
                RawGitObject(OBJ_BLOB, newBlobBytes),
                RawGitObject(OBJ_TREE, treeBytes),
                RawGitObject(OBJ_COMMIT, commitBytes),
            ),
        )
        val oldSha = snapshot.headCommitSha.ifBlank { "0".repeat(40) }
        val refName = snapshot.branchRef.ifBlank { "refs/heads/master" }
        val commandLine = pktLine("$oldSha $commitSha $refName\u0000report-status\n") + "0000"
        val payload = ByteArrayOutputStream().apply {
            write(commandLine.toByteArray(Charsets.US_ASCII))
            write(pack)
        }.toByteArray()

        val pushReq = Request.Builder()
            .url("${wikiBaseUrl(owner, repo)}/git-receive-pack")
            .header("Authorization", authHeader())
            .header("Content-Type", "application/x-git-receive-pack-request")
            .header("Accept", "application/x-git-receive-pack-result")
            .header("User-Agent", "git/2.45.0 CommitShip")
            .post(payload.toRequestBody("application/x-git-receive-pack-request".toMediaType()))
            .build()
        client.newCall(pushReq).execute().use { resp ->
            val respText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || respText.contains("ng ", ignoreCase = true)) {
                throw IllegalStateException("Wiki push failed (HTTP ${resp.code}): ${respText.take(200)}")
            }
        }
        commitSha
    }

    companion object {
        internal const val OBJ_COMMIT = 1
        internal const val OBJ_TREE = 2
        internal const val OBJ_BLOB = 3
        private const val OBJ_OFS_DELTA = 6
        private const val OBJ_REF_DELTA = 7

        internal fun buildUpdatedTreeEntries(
            snapshot: WikiSnapshot,
            cleanFile: String,
            newBlobSha: String,
        ): List<GitTreeEntry> {
            val baseEntries = if (snapshot.treeEntries.isNotEmpty()) {
                snapshot.treeEntries
            } else {
                snapshot.pages.map { GitTreeEntry("100644", it.filename, it.blobSha) }
            }
            val existingMatch = baseEntries.firstOrNull {
                it.mode != "40000" && it.name.equals(cleanFile, ignoreCase = true)
            }
            val targetName = existingMatch?.name ?: cleanFile
            val targetMode = existingMatch?.mode ?: "100644"
            return baseEntries.filterNot {
                it.mode != "40000" && it.name.equals(cleanFile, ignoreCase = true)
            } + GitTreeEntry(targetMode, targetName, newBlobSha)
        }

        internal fun pktLine(s: String): String {
            val len = s.toByteArray(Charsets.UTF_8).size + 4
            return "%04x%s".format(len, s)
        }

        internal fun parseUploadPackHeadRef(raw: ByteArray): Pair<String, String> {
            val text = String(raw, Charsets.UTF_8)
            val re = Regex("""([0-9a-f]{40})\s+(HEAD|refs/heads/\S+)""")
            var headSha = ""
            var branchRef = "refs/heads/master"
            for (m in re.findAll(text)) {
                val sha = m.groupValues[1]
                val ref = m.groupValues[2].substringBefore('\u0000')
                if (ref == "HEAD" && headSha.isBlank()) headSha = sha
                if (ref.startsWith("refs/heads/")) {
                    branchRef = ref
                    if (headSha.isBlank()) headSha = sha
                }
            }
            return headSha to branchRef
        }

        internal fun indexOfPackHeader(raw: ByteArray): Int {
            for (i in 0..raw.size - 4) {
                if (raw[i] == 'P'.code.toByte() && raw[i + 1] == 'A'.code.toByte() &&
                    raw[i + 2] == 'C'.code.toByte() && raw[i + 3] == 'K'.code.toByte()
                ) return i
            }
            return -1
        }

        internal fun gitObjectSha(typeName: String, content: ByteArray): String {
            val md = MessageDigest.getInstance("SHA-1")
            md.update("$typeName ${content.size}\u0000".toByteArray(Charsets.US_ASCII))
            md.update(content)
            return md.digest().joinToString("") { "%02x".format(it) }
        }

        internal fun typeName(type: Int): String = when (type) {
            OBJ_COMMIT -> "commit"
            OBJ_TREE -> "tree"
            OBJ_BLOB -> "blob"
            else -> "tag"
        }

        internal fun buildTreeBytes(entries: List<GitTreeEntry>): ByteArray {
            // Canonical Git tree ordering treats directory entries ("40000") as having a trailing '/'.
            val sorted = entries.sortedBy { if (it.mode == "40000") "${it.name}/" else it.name }
            val out = ByteArrayOutputStream()
            for (e in sorted) {
                out.write("${e.mode} ${e.name}\u0000".toByteArray(Charsets.UTF_8))
                out.write(hexToBytes(e.shaHex))
            }
            return out.toByteArray()
        }

        internal fun parseTreeEntries(data: ByteArray): List<GitTreeEntry> {
            val result = mutableListOf<GitTreeEntry>()
            var pos = 0
            while (pos < data.size) {
                val space = data.indexOfByte(' '.code.toByte(), pos)
                val nul = data.indexOfByte(0, space + 1)
                if (space < 0 || nul < 0 || nul + 21 > data.size) break
                val mode = String(data, pos, space - pos, Charsets.US_ASCII)
                val name = String(data, space + 1, nul - space - 1, Charsets.UTF_8)
                val sha = data.copyOfRange(nul + 1, nul + 21).joinToString("") { "%02x".format(it) }
                result += GitTreeEntry(mode, name, sha)
                pos = nul + 21
            }
            return result
        }

        internal fun parseCommitTreeSha(commitData: ByteArray): String {
            val text = String(commitData, Charsets.UTF_8)
            val line = text.lines().firstOrNull { it.startsWith("tree ") } ?: return ""
            return line.removePrefix("tree ").trim()
        }

        internal fun buildPackfile(objects: List<RawGitObject>): ByteArray {
            val out = ByteArrayOutputStream()
            out.write("PACK".toByteArray(Charsets.US_ASCII))
            writeBe32(out, 2) // version 2
            writeBe32(out, objects.size)
            for (obj in objects) {
                var size = obj.data.size
                var first = ((obj.type and 7) shl 4) or (size and 0x0F)
                size = size ushr 4
                if (size > 0) first = first or 0x80
                out.write(first)
                while (size > 0) {
                    var b = size and 0x7F
                    size = size ushr 7
                    if (size > 0) b = b or 0x80
                    out.write(b)
                }
                val def = Deflater()
                def.setInput(obj.data)
                def.finish()
                val buf = ByteArray(1024)
                while (!def.finished()) {
                    val n = def.deflate(buf)
                    if (n > 0) out.write(buf, 0, n)
                }
                def.end()
            }
            val body = out.toByteArray()
            val sha1 = MessageDigest.getInstance("SHA-1").digest(body)
            return body + sha1
        }

        internal fun parsePackfile(pack: ByteArray): Map<String, RawGitObject> {
            if (pack.size < 12) return emptyMap()
            val count = be32(pack, 8)
            var pos = 12
            val bySha = LinkedHashMap<String, RawGitObject>()
            val byOffset = LinkedHashMap<Int, RawGitObject>()

            for (i in 0 until count) {
                if (pos >= pack.size - 20) break
                val objStart = pos
                var b = pack[pos++].toInt() and 0xFF
                val type = (b ushr 4) and 7
                var shift = 4
                while ((b and 0x80) != 0) {
                    b = pack[pos++].toInt() and 0xFF
                    shift += 7
                }
                var baseObj: RawGitObject? = null
                if (type == OBJ_OFS_DELTA) {
                    var c = pack[pos++].toInt() and 0xFF
                    var negOffset = c and 0x7F
                    while ((c and 0x80) != 0) {
                        c = pack[pos++].toInt() and 0xFF
                        negOffset = ((negOffset + 1) shl 7) or (c and 0x7F)
                    }
                    baseObj = byOffset[objStart - negOffset]
                } else if (type == OBJ_REF_DELTA) {
                    val refSha = pack.copyOfRange(pos, pos + 20).joinToString("") { "%02x".format(it) }
                    pos += 20
                    baseObj = bySha[refSha]
                }

                val (inflated, consumed) = inflateAt(pack, pos)
                pos += consumed

                val resolved = if (type == OBJ_OFS_DELTA || type == OBJ_REF_DELTA) {
                    val base = baseObj ?: continue
                    RawGitObject(base.type, applyGitDelta(base.data, inflated))
                } else {
                    RawGitObject(type, inflated)
                }
                val sha = gitObjectSha(typeName(resolved.type), resolved.data)
                bySha[sha] = resolved
                byOffset[objStart] = resolved
            }
            return bySha
        }

        private fun inflateAt(pack: ByteArray, offset: Int): Pair<ByteArray, Int> {
            val inf = Inflater()
            inf.setInput(pack, offset, pack.size - offset)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(2048)
            while (!inf.finished() && !inf.needsInput()) {
                val n = inf.inflate(buf)
                if (n > 0) out.write(buf, 0, n) else break
            }
            val consumed = inf.totalIn
            inf.end()
            return out.toByteArray() to consumed
        }

        private fun applyGitDelta(base: ByteArray, delta: ByteArray): ByteArray {
            var pos = 0
            fun readVarInt(): Int {
                var v = 0; var shift = 0
                while (pos < delta.size) {
                    val b = delta[pos++].toInt() and 0xFF
                    v = v or ((b and 0x7F) shl shift)
                    if ((b and 0x80) == 0) break
                    shift += 7
                }
                return v
            }
            readVarInt() // base size
            readVarInt() // result size
            val out = ByteArrayOutputStream()
            while (pos < delta.size) {
                val cmd = delta[pos++].toInt() and 0xFF
                if ((cmd and 0x80) != 0) {
                    var cpOff = 0; var cpSize = 0
                    if ((cmd and 0x01) != 0) cpOff = cpOff or (delta[pos++].toInt() and 0xFF)
                    if ((cmd and 0x02) != 0) cpOff = cpOff or ((delta[pos++].toInt() and 0xFF) shl 8)
                    if ((cmd and 0x04) != 0) cpOff = cpOff or ((delta[pos++].toInt() and 0xFF) shl 16)
                    if ((cmd and 0x08) != 0) cpOff = cpOff or ((delta[pos++].toInt() and 0xFF) shl 24)
                    if ((cmd and 0x10) != 0) cpSize = cpSize or (delta[pos++].toInt() and 0xFF)
                    if ((cmd and 0x20) != 0) cpSize = cpSize or ((delta[pos++].toInt() and 0xFF) shl 8)
                    if ((cmd and 0x40) != 0) cpSize = cpSize or ((delta[pos++].toInt() and 0xFF) shl 16)
                    if (cpSize == 0) cpSize = 0x10000
                    out.write(base, cpOff, cpSize)
                } else if (cmd > 0) {
                    out.write(delta, pos, cmd)
                    pos += cmd
                }
            }
            return out.toByteArray()
        }

        private fun writeBe32(out: ByteArrayOutputStream, v: Int) {
            out.write((v ushr 24) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write(v and 0xFF)
        }

        private fun be32(b: ByteArray, o: Int): Int =
            ((b[o].toInt() and 0xFF) shl 24) or
                ((b[o + 1].toInt() and 0xFF) shl 16) or
                ((b[o + 2].toInt() and 0xFF) shl 8) or
                (b[o + 3].toInt() and 0xFF)

        private fun hexToBytes(hex: String): ByteArray =
            ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }

        private fun ByteArray.indexOfByte(target: Byte, from: Int): Int {
            for (i in from until size) if (this[i] == target) return i
            return -1
        }
    }
}
