package app.dung30s.knowledge

import app.dung30s.common.Json
import org.springframework.core.io.ClassPathResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Retrieval over the real seed cards, without Spring or a database. */
class RetrieverTest {
  private val cards: List<ScamCard> = ClassPathResource("data/cards.json").inputStream.use {
    Json.mapper.readValue<List<CardSeed>>(it, Json.mapper.typeFactory.constructCollectionType(List::class.java, CardSeed::class.java))
  }.map { it.toEntity() }

  private val retriever = CardRetriever(FakeRepo(cards)).also { it.rebuild() }

  private fun top(q: String, signals: List<String> = emptyList()) = retriever.search(q, signals, limit = 1).firstOrNull()?.card?.id

  @Test fun `police impersonation`() = assertEquals("gia-danh-cong-an-tai-khoan-tam-giu", top("Tôi là cán bộ công an, tài khoản em liên quan rửa tiền, chuyển vào tài khoản tạm giữ để xác minh"))

  @Test fun `task scam typed without tone marks`() = assertEquals("viec-nhe-luong-cao-nhiem-vu", top("lam nhiem vu like don huong hoa hong, nap tien nhiem vu dau tien"))

  @Test fun `friend borrowing money`() = assertEquals("chiem-zalo-vay-tien", top("Ê mày ơi cho tao mượn 500k tới thứ 6 tao trả nha, tháng này tao kẹt quá."))

  @Test fun `tutor scam`() = assertEquals("gia-su-online-phi-ho-so", top("Chị tìm gia sư cho con lớp 9, em chuyển phí nhận lớp trước nhé"))

  @Test fun `seller targeted by fake buyer`() = assertEquals("khach-gia-link-nhan-tien", top("Shop ơi mình chuyển tiền rồi, bấm link này để nhận tiền và nhập OTP xác nhận nha"))

  @Test fun `profile ranking prefers cards for the user's group`() {
    val ids = retriever.forProfile(listOf("Tự kinh doanh", "Mua bán online"), 3).map { it.card.id }
    assertTrue("khach-gia-link-nhan-tien" in ids, ids.toString())
  }
}

private class FakeRepo(private val cards: List<ScamCard>) : ScamCardRepository, org.springframework.data.jpa.repository.JpaRepository<ScamCard, String> by NotImplemented {
  override fun findByStatus(status: String) = cards.filter { it.status == status }
}

@Suppress("UNCHECKED_CAST")
private val NotImplemented: org.springframework.data.jpa.repository.JpaRepository<ScamCard, String> =
  java.lang.reflect.Proxy.newProxyInstance(ScamCardRepository::class.java.classLoader, arrayOf(org.springframework.data.jpa.repository.JpaRepository::class.java)) { _, m, _ ->
    throw UnsupportedOperationException(m.name)
  } as org.springframework.data.jpa.repository.JpaRepository<ScamCard, String>
