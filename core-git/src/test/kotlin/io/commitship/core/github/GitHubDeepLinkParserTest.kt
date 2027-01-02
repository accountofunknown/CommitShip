package io.commitship.core.github

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GitHubDeepLinkParserTest {

    @Test
    fun parsesRepoPullIssueActionsReleasesDiscussionsAndFileBlob() {
        assertEquals(
            GitHubDeepLinkTarget.Repo("accountofunknown", "CommitShip"),
            GitHubDeepLinkParser.parse("https://github.com/accountofunknown/CommitShip"),
        )
        assertEquals(
            GitHubDeepLinkTarget.PullRequest("accountofunknown", "CommitShip", 42),
            GitHubDeepLinkParser.parse("https://github.com/accountofunknown/CommitShip/pull/42#discussion_r1"),
        )
        assertEquals(
            GitHubDeepLinkTarget.Issue("accountofunknown", "CommitShip", 18),
            GitHubDeepLinkParser.parse("https://www.github.com/accountofunknown/CommitShip/issues/18?utm=1"),
        )
        assertEquals(
            GitHubDeepLinkTarget.Actions("accountofunknown", "CommitShip"),
            GitHubDeepLinkParser.parse("https://github.com/accountofunknown/CommitShip/actions/runs/999"),
        )
        assertEquals(
            GitHubDeepLinkTarget.Releases("accountofunknown", "CommitShip"),
            GitHubDeepLinkParser.parse("https://github.com/accountofunknown/CommitShip/releases/tag/v3.2.0"),
        )
        assertEquals(
            GitHubDeepLinkTarget.Discussions("accountofunknown", "CommitShip"),
            GitHubDeepLinkParser.parse("https://github.com/accountofunknown/CommitShip/discussions/7"),
        )
        assertEquals(
            GitHubDeepLinkTarget.FileBlob("accountofunknown", "CommitShip", "main", "app/build.gradle.kts"),
            GitHubDeepLinkParser.parse("https://github.com/accountofunknown/CommitShip/blob/main/app/build.gradle.kts"),
        )
    }

    @Test
    fun parsesUserProfileAndRejectsReservedOrExternalUrls() {
        assertEquals(
            GitHubDeepLinkTarget.UserProfile("octocat"),
            GitHubDeepLinkParser.parse("https://github.com/octocat"),
        )
        assertNull(GitHubDeepLinkParser.parse("https://github.com/settings/tokens"))
        assertNull(GitHubDeepLinkParser.parse("https://example.com/accountofunknown/CommitShip"))
        assertNull(GitHubDeepLinkParser.parse(""))
    }
}
