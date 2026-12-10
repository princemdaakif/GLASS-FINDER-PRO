package com.glassfinderpro.aakif

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ExampleUnitTest {
  @Test
  fun testApiMobiles() {
        val client = OkHttpClient()
        val procin = JSONObject().apply {
            put("category_id", "")
            put("keyword", "V70")
            put("mobile_name", "")
            put("pageIndex", 1)
            put("pageSize", 2)
            put("site_id", 9159)
        }
        val requestBody = FormBody.Builder()
            .add("DbApiAddr", "define_getGoods")
            .add("Procin", procin.toString())
            .add("Procout", "{\"code\":0,\"msg\":\"\"}")
            .build()
        val request = Request.Builder()
            .url("https://saasgwghmtwoapi.doking.net/api/TDMall/Public/PublicApiDefine")
            .addHeader("User-Agent", "Mozilla/5.0")
            .addHeader("Authorization", WeilitelAuth.authHeaderValue)
            .post(requestBody)
            .build()
            
        val response = client.newCall(request).execute()
        File("output.txt").writeText(response.body?.string() ?: "Empty")
  }
}
