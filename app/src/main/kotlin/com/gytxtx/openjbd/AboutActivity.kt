package com.gytxtx.openjbd

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity

class AboutActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppSettings.preferredContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppSettings.applyThemePreference(this)
        super.onCreate(savedInstanceState)
        val version = appVersionName()
        enableEdgeToEdge()
        setContent {
            OpenJbdTheme {
                AboutScreen(
                    version = version,
                    repositoryUrl = REPOSITORY_URL,
                    onOpenSource = { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(REPOSITORY_URL))) },
                    onOpenLicenses = { startActivity(Intent(this, LicensesActivity::class.java)) },
                    onBack = ::finish
                )
            }
        }
    }

    private fun appVersionName(): String {
        return try {
            val info = packageManager.getPackageInfo(packageName, 0)
            info.versionName ?: getString(R.string.about_version_unknown)
        } catch (_: PackageManager.NameNotFoundException) {
            getString(R.string.about_version_unknown)
        }
    }

    private companion object {
        const val REPOSITORY_URL = "https://github.com/gytxtx/OpenJBD"
    }
}
