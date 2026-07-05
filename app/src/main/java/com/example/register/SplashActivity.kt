package com.example.register

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val content = findViewById<View>(R.id.splashContent)
        val quoteContainer = findViewById<View>(R.id.quoteContainer)
        val tvQuoteText = findViewById<TextView>(R.id.tvQuoteText)
        val tvQuoteAuthor = findViewById<TextView>(R.id.tvQuoteAuthor)
        val tvQuoteWork = findViewById<TextView>(R.id.tvQuoteWork)

        // Ensure initial state: invisible
        content.alpha = 0f
        quoteContainer.alpha = 0f

        // Quote randomization
        val quotes = resources.getStringArray(R.array.splash_quotes)
        if (quotes.isNotEmpty()) {
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
            val usedIndicesStr = prefs.getString("used_quotes_indices", "") ?: ""
            val usedIndices = if (usedIndicesStr.isEmpty()) mutableSetOf<Int>() 
                             else usedIndicesStr.split(",").map { it.toInt() }.toMutableSet()
            
            val availableIndices = quotes.indices.filter { it !in usedIndices }
            val selectedIndex = if (availableIndices.isNotEmpty()) {
                availableIndices.random()
            } else {
                usedIndices.clear()
                quotes.indices.random()
            }
            
            usedIndices.add(selectedIndex)
            prefs.edit().putString("used_quotes_indices", usedIndices.joinToString(",")).apply()

            val randomQuote = quotes[selectedIndex]
            val parts = randomQuote.split("|")
            if (parts.size >= 2) {
                tvQuoteText.text = getString(R.string.quote_format, parts[0].replace("/", "\n"))
                tvQuoteAuthor.text = getString(R.string.author_format, parts[1])
                if (parts.size > 2 && parts[2].isNotEmpty()) {
                    tvQuoteWork.text = getString(R.string.work_format, parts[2])
                    tvQuoteWork.visibility = View.VISIBLE
                } else {
                    tvQuoteWork.visibility = View.GONE
                }
            }
        }

        // 1. Fade In
        content.animate().alpha(1f).setDuration(800).start()
        quoteContainer.animate().alpha(1f).setDuration(800).start()
        
        // 2. Fade Out after delay
        Handler(Looper.getMainLooper()).postDelayed({
            content.animate().alpha(0f).setDuration(600).start()
            quoteContainer.animate().alpha(0f).setDuration(600).start()
        }, 4400)

        // Final transition to next activity
        Handler(Looper.getMainLooper()).postDelayed({
            proceedToNext()
        }, 5000)
    }

    private fun proceedToNext() {
        val settingsManager = SettingsManager(this)
        val intent = when {
            !settingsManager.isSetupComplete() -> Intent(this, SetupActivity::class.java)
            settingsManager.biometricEnabled -> Intent(this, LockActivity::class.java)
            else -> Intent(this, MainActivity::class.java)
        }
        startActivity(intent)
        finish()
    }
}
