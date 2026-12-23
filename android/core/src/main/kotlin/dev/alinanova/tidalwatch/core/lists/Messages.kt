package dev.alinanova.tidalwatch.core.lists

// Copied from the web app character for character; a golden test compares every string.

/** For the reminder that a shark week may be coming. */
val HEADS_UP: List<Message> =
    listOf(
        Message(
            "🦈 Sharks are in the water",
            "Shark week might start in the next few days. Pack your supplies.",
        ),
        Message("🦈 Fin spotted on the horizon", "Shark week could surface in the next few days."),
        Message(
            "🌊 The tide is turning",
            "Shark week may be on its way. Maybe pack a heat pack too.",
        ),
        Message("🦈 Shark sighting likely", "Keep supplies close for the next few days."),
        Message("🌊 Choppy waters ahead", "Shark week might be close. Be gentle with yourself."),
    )

/** For a check-in from the latest start to its end. */
val CHECKIN_SHARK: List<Message> =
    listOf(
        Message("🌊 How's the water today?", "Tap to note how you feel."),
        Message("🦈 Quick check-in: how are you feeling?", "Tap to note it in a few seconds."),
        Message("🌊 Checking in", "How are the waves today? Tap to log."),
        Message("🦈 Hello from the deep end", "Anything you want to note about today?"),
        Message("🌊 Gentle check-in", "Be kind to yourself. Tap to note how today feels."),
    )

/** For a check-in on any other day. */
val CHECKIN_OTHER: List<Message> =
    listOf(
        Message("🐚 Quick check-in: any aches or moods today?", "Tap to note them."),
        Message("🌊 Calm waters? Tap to note how you feel.", "A few taps is plenty."),
        Message("🐚 Checking in", "Anything to note today? Small things count."),
        Message("🦈 Fin-free day?", "Tap to note how you feel, if you like."),
        Message("🌊 Quick check-in", "How are you doing today? Tap to log."),
    )
