package app.dung30s.common

import kotlin.test.Test
import kotlin.test.assertEquals

class RedactTest {
  @Test fun `saved quotes keep money but mask accounts and phones`() {
    assertEquals("Em phải chuyển 15.000.000đ vào STK •••789", Redact.keepMoney("Em phải chuyển 15.000.000đ vào STK 0123456789"))
    assertEquals("chuyển 5.000.000 đồng gấp", Redact.keepMoney("chuyển 5.000.000 đồng gấp"))
    assertEquals("gọi •••567 trong 30 phút", Redact.keepMoney("gọi 0901.234.567 trong 30 phút"))
    // A thousands-grouped number with no currency after it ("trong" is not "tr") is still masked.
    assertEquals("số •••789 trong hồ sơ", Redact.keepMoney("số 123.456.789 trong hồ sơ"))
  }
}
