package com.example

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Cover screen shown on launch. The 3-line menu button asks for the password to open the app. */
class CoverActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_cover)
        val web = findViewById<WebView>(R.id.web_cover)
        web.settings.javaScriptEnabled = true
        web.webChromeClient = WebChromeClient() // shows the page's alert() boxes
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (request.url.toString().startsWith("app://menu")) askPassword()
                return true // the cover page never navigates away
            }
        }
        web.loadUrl("file:///android_asset/indexv2.html")
    }

    private fun askPassword() {
        val input = EditText(this).apply {
            hint = "Password"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val padding = (24 * resources.displayMetrics.density).toInt()
        val box = FrameLayout(this).apply {
            setPadding(padding, 0, padding, 0)
            addView(input)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Enter password")
            .setView(box)
            .setNegativeButton(R.string.btn_cancel, null)
            .setPositiveButton("OK") { _, _ ->
                if (input.text.toString() == PASSWORD) {
                    startActivity(Intent(this, MainActivity::class.java))
                } else {
                    Toast.makeText(this, "Wrong password", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private companion object {
        const val PASSWORD = "hasib99"
    }
}
