package dev.alinanova.tidalwatch.core.lists

// Copied from the web app character for character; a golden test compares every string.

/**
 * The built-in symptoms, in the order they are offered. These are keys: what is stored, counted,
 * put in backups and sent in the tips summary. They never change with the language. The words shown
 * are :app's resources.
 */
val DEFAULT_SYMPTOMS: List<String> =
    listOf(
        "cramps",
        "bloating",
        "back pain",
        "headache",
        "chest tenderness",
        "tiredness",
        "low mood",
        "irritable",
        "anxious",
        "dysphoria",
        "skin breakouts",
        "cravings",
        "nausea",
        "trouble sleeping",
    )

/** The things the user may wear or use that the app suggests. Keys, as [DEFAULT_SYMPTOMS] are. */
val GEAR_SUGGESTIONS: List<String> =
    listOf(
        "binder",
        "packer",
        "STP",
        "compression top",
        "tape",
        "pads",
        "absorbent underwear",
        "cup",
        "tampons",
    )

/** The daily shark facts, in the order `factOfDay` counts them. */
val SHARK_FACTS: List<String> =
    listOf(
        "Sharks have been around for over 400 million years, long before the dinosaurs.",
        "Sharks have no bones. Their skeletons are made of bendy cartilage.",
        "Many sharks keep replacing their teeth throughout their lives.",
        "The whale shark is the largest fish in the world, and it eats tiny plankton.",
        "Some sharks glow in the dark, shining green under blue light.",
        "Greenland sharks can live for centuries, maybe even four hundred years.",
        "Sharks can sense tiny electric fields in the water using special pores called ampullae of Lorenzini.",
        "Shark skin is covered in tiny tooth-like scales that help them glide through the water.",
        "The dwarf lantern shark is small enough to sit in your hand.",
        "A hammerhead's wide head helps it sense a bigger area around it.",
        "Sharks have no swim bladder. Many have a large oily liver that helps them float.",
        "Some sharks need to keep swimming to breathe, while others can rest and pump water over their gills.",
        "Bull sharks can swim up rivers into fresh water.",
        "There are more than 500 different kinds of sharks.",
        "Many sharks have a third eyelid that slides across to protect their eyes.",
        "The shortfin mako is one of the fastest sharks in the sea.",
        "Basking sharks are the second-largest fish, and they gently filter plankton from the water.",
        "A thresher shark's tail can be as long as the rest of its body.",
        "The epaulette shark can wiggle along the reef on its fins, almost like walking.",
        "A group of sharks is sometimes called a shiver.",
        "Each whale shark has its own pattern of spots, a bit like a fingerprint.",
        "Sharks help keep ocean life in balance.",
        "The megamouth shark was only discovered in 1976.",
        "Greenland sharks swim very slowly, slower than a gentle stroll.",
        "Whale sharks have thousands of tiny teeth, but they filter their food from the water instead.",
        "Sharks have a lateral line, a row of sensors along their sides that feels movement in the water.",
        "Blue sharks can travel across entire oceans.",
        "Bonnethead sharks are one of the few sharks known to digest seagrass.",
        "Sharks existed before trees did.",
        "A shark's sense of smell can pick up very faint scents in the water.",
    )
