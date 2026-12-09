package net.meekorah.hestia

import android.content.Intent
import android.os.Bundle

class ContactsAliasActivity : MainActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        intentState = Intent(this, MainActivity::class.java).apply {
            action = "net.meekorah.hestia.ACTION_VIEW_CONTACTS"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        super.onCreate(savedInstanceState)
    }
}
