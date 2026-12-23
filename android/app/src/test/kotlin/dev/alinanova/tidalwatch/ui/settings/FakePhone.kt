package dev.alinanova.tidalwatch.ui.settings

/** A phone that says what it is told to, and counts the openings of its settings. */
class FakePhone {
  var permission = true
  var headsUpChannel = true
  var checkInChannel = true
  var opened = 0

  val allows =
      PhoneAllows(
          headsUp = { permission && headsUpChannel },
          checkIn = { permission && checkInChannel },
          permission = { permission },
          openSettings = { opened++ },
      )
}
