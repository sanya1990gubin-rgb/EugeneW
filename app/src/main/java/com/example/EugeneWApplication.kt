package com.example

import android.app.Application
import com.example.core.data.BrowserDatabase
import com.example.core.data.BrowserPreferences
import com.example.core.data.BrowserRepository

class EugeneWApplication : Application() {
    val database: BrowserDatabase by lazy { BrowserDatabase.getInstance(this) }
    val repository: BrowserRepository by lazy { BrowserRepository(database.browserDao()) }
    val preferences: BrowserPreferences by lazy { BrowserPreferences(this) }
}
