package dev.alinanova.tidalwatch.core.backup

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** What is not a backup, or is one from a newer app. */
class RefuseBackupTest {
  @Test
  fun whatIsNotAJsonObjectIsNotABackup() {
    assertNotABackup(
        "",
        "   ",
        "hello",
        "{",
        "[]",
        """["2025-03-01"]""",
        "5",
        "null",
        """"starts"""",
        """{"starts": []""",
        """{"starts": []} x""",
        """{"starts": [],}""",
        """{starts: []}""",
        """{"starts": ["\u12""",
    )
  }

  @Test
  fun otherJsonFilesAreNotABackup() {
    assertNotABackup(
        "{}",
        """{"name": "something else", "version": 2}""",
        """{"version": 2}""",
        """{"version": 9}""",
        """{"starts": "2025-03-01"}""",
        """{"starts": {}}""",
        """{"logs": {}, "settings": {}}""",
        """{"sharkWeeks": [], "days": []}""",
    )
  }

  @Test
  fun aMarkedFileNeedsTheRightMarkAWholeVersionAndBothLists() {
    val lists = """"sharkWeeks": [], "days": []"""
    assertNotABackup(
        """{"format": "other", "version": 2, $lists}""",
        """{"format": null, "version": 2, "starts": []}""",
        """{"format": "other", "starts": []}""",
        """{"format": "tidal-watch-backup", $lists}""",
        """{"format": "tidal-watch-backup", "version": "2", $lists}""",
        """{"format": "tidal-watch-backup", "version": 2.0, $lists}""",
        """{"format": "tidal-watch-backup", "version": "3"}""",
        """{"format": "tidal-watch-backup", "version": 1, "starts": []}""",
        """{"format": "tidal-watch-backup", "version": 0, $lists}""",
        """{"format": "tidal-watch-backup", "version": -99999999999999999999, $lists}""",
        """{"format": "tidal-watch-backup", "version": 2}""",
        """{"format": "tidal-watch-backup", "version": 2, "sharkWeeks": []}""",
        """{"format": "tidal-watch-backup", "version": 2, "days": []}""",
        """{"format": "tidal-watch-backup", "version": 2, "sharkWeeks": {}, "days": []}""",
        """{"format": "tidal-watch-backup", "version": 2, "sharkWeeks": [], "days": null}""",
    )
  }

  @Test
  fun aVersionAboveTwoIsTooNew() {
    val cases = mapOf("3" to 3, "41" to 41, "99999999999999999999" to Int.MAX_VALUE)
    for ((written, version) in cases) {
      val text = """{"format": "tidal-watch-backup", "version": $written}"""
      assertEquals(BackupRead.TooNew(version), readBackup(text), text)
    }
  }

  private fun assertNotABackup(vararg texts: String) {
    for (text in texts) assertEquals(BackupRead.NotABackup, readBackup(text), text)
  }
}
