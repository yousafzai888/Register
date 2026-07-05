package com.example.register

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.register.databinding.ActivityCspiInfoBinding

class CspiInfoActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCspiInfoBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCspiInfoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { finish() }
    }
}
