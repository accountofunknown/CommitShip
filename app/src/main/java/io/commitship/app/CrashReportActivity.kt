package io.commitship.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Pure Android-framework crash diagnostic screen running in an isolated `:crash` process.
 * Has zero Compose/AndroidX dependencies so it remains usable even if AndroidX/Compose fails at startup.
 */
class CrashReportActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val trace = intent.getStringExtra(EXTRA_STACK_TRACE)
            ?.takeIf { it.isNotBlank() }
            ?: runCatching {
                File(filesDir, CommitShipApplication.CRASH_LOG_FILE)
                    .takeIf { it.exists() }
                    ?.readText()
            }.getOrNull()
            ?: "No stack trace captured."

        val dp = resources.displayMetrics.density
        fun Int.dpPx(): Int = (this * dp).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F1419"))
            setPadding(16.dpPx(), 40.dpPx(), 16.dpPx(), 20.dpPx())
        }

        val titleView = TextView(this).apply {
            text = "CommitShip Crash Diagnostics"
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 18f
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        root.addView(titleView)

        val subtitleView = TextView(this).apply {
            text = "Copy the stack trace below so the exact crash can be fixed."
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 13f
            setPadding(0, 4.dpPx(), 0, 12.dpPx())
        }
        root.addView(subtitleView)

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
            setPadding(0, 0, 0, 12.dpPx())
        }

        val copyBtn = Button(this).apply {
            text = "Copy Stack Trace"
            setOnClickListener {
                val cm = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("CommitShip Crash Log", trace))
                Toast.makeText(this@CrashReportActivity, "Crash log copied", Toast.LENGTH_SHORT).show()
            }
        }
        buttonRow.addView(copyBtn)

        val closeBtn = Button(this).apply {
            text = "Close"
            setOnClickListener { finishAffinity() }
        }
        buttonRow.addView(closeBtn)
        root.addView(buttonRow)

        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            )
            setBackgroundColor(Color.parseColor("#161C24"))
        }

        val traceView = TextView(this).apply {
            text = trace
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(12.dpPx(), 12.dpPx(), 12.dpPx(), 12.dpPx())
        }
        scrollView.addView(traceView)
        root.addView(scrollView)

        setContentView(root)
    }

    companion object {
        const val EXTRA_STACK_TRACE = "io.commitship.app.EXTRA_STACK_TRACE"
    }
}
