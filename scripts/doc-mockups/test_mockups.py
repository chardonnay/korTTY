"""Small offline regression tests independent of fonts, displays and the application."""

import copy
import json
import unittest

import registry

from build import REGISTRY, dump, resolve


class WalkthroughTest(unittest.TestCase):
    def test_english_covers_every_step_and_keeps_the_same_frames(self):
        english = registry.english()
        self.assertEqual(english.keys(), REGISTRY.keys())
        for page, scene in REGISTRY.items():
            localized = english[page]
            self.assertTrue(localized["title"].strip())
            for de, en in zip(scene["steps"], localized["steps"], strict=True):
                self.assertEqual(de["frame"], en["frame"])
                self.assertNotEqual(de["caption"], en["caption"])
        self.assertEqual(english["features/connections"]["steps"][1]["text"], "User")
        self.assertEqual(REGISTRY["features/connections"]["steps"][1]["text"], "Benutzer")

    def test_control_moves_with_its_bounds(self):
        step = {"node": "connect"}
        for x, y, w in [(10, 30, 40), (60, 35, 92)]:
            box = resolve(step, [["id", x, y, w, 24, "connect"]], (2, 4), (180, 100))
            self.assertEqual(box, [x + 2, y + 4, w, 24])

    def test_missing_ambiguous_or_clipped_target_fails(self):
        row = ["c", 12, 5, 50, 21, "TextField"]
        for rows in [[], [row, row], [["c", 90, 5, 50, 21, "TextField"]]]:
            with self.assertRaises(ValueError):
                resolve({"control": "TextField"}, rows, (0, 0), (100, 70))

    def test_coverage_fails_if_a_feature_is_missing(self):
        registry.check(REGISTRY)
        entries = copy.deepcopy(REGISTRY)
        del entries["features/sftp"]
        with self.assertRaisesRegex(ValueError, "features/sftp"):
            registry.check(entries)

    def test_inline_payload_cannot_close_a_script(self):
        example = "</script><script>unexpected()</script>"
        self.assertNotIn("<", dump(example))
        self.assertEqual(json.loads(dump(example)), example)


if __name__ == "__main__":
    unittest.main()
