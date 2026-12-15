package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.localization.AppLanguage
import com.example.core.localization.localizedResources
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read localized app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val enName = context.localizedResources(AppLanguage.ENGLISH).getString(R.string.app_name)
        val mlName = context.localizedResources(AppLanguage.MALAYALAM).getString(R.string.app_name)
        assertEquals("Nool", enName)
        assertEquals("നൂൽ", mlName)
    }
}
