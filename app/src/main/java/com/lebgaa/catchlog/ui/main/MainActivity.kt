package com.lebgaa.catchlog.ui.main

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.main_fragment_container, LauncherFragment())
                .commit()
        }
    }
}
