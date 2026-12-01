package app.dung30s.pet

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PetTest {
  @Test fun `stages by experience`() {
    assertEquals("Mèo con", PetService.stageFor(0).name)
    assertEquals("Mèo con", PetService.stageFor(99).name)
    assertEquals("Mèo nhỡ", PetService.stageFor(100).name)
    assertEquals("Hộ vệ Tofu", PetService.stageFor(5000).name)
  }

  @Test fun `drill points reward stopping right at the first signal, not before it`() {
    assertEquals(30, PetService.drillXp("won", 0))
    assertEquals(20, PetService.drillXp("won", 1))
    assertEquals(10, PetService.drillXp("won", 2))
    assertEquals(10, PetService.drillXp("won", 9))
    assertEquals(5, PetService.drillXp("early", null))
    assertEquals(5, PetService.drillXp("missed", null))
    assertTrue(PetService.drillXp("early", null) < PetService.drillXp("won", 2))
  }

  @Test fun `stages grow in order and all lessons can reach the top`() {
    val mins = PetService.STAGES.map { it.minXp }
    assertEquals(mins.sorted(), mins)
    // 22 cards + 4 guides, 5 questions each, without any double days or checks.
    assertTrue(26 * 5 * PetService.XP_PER_RIGHT >= PetService.STAGES.last().minXp)
  }
}
