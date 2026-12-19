package com.vaditim.notes

import android.app.Application
import com.vaditim.notes.design.Design
import com.vaditim.notes.design.Preferences

class NotesApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Design.install(this)
        Preferences.install(this)
    }
}
