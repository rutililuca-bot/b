package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Sala Turni", appName)
  }

  @Test
  fun `fileProvider resolves uri for shared pdf cache file`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pdfDir = java.io.File(context.cacheDir, "pdfs").apply { mkdirs() }
    val pdfFile = java.io.File(pdfDir, com.example.export.ExportUtils.pdfTeamFileName(2026, 12))
    pdfFile.writeBytes("%PDF-1.4\n".toByteArray())

    val uri = androidx.core.content.FileProvider.getUriForFile(
      context,
      "${context.packageName}.fileprovider",
      pdfFile,
    )
    org.junit.Assert.assertTrue(uri.toString().contains("Turni_Squadra_Dicembre_2026.pdf"))
  }
}
