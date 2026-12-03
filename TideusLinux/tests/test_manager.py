import unittest

from backend.manager import (
    MAX_BINDER_SLOTS,
    ManagerError,
    binder_triplet,
    image_for_version,
    validate_name,
)


class ManagerValidationTests(unittest.TestCase):
    def test_validates_and_normalises_name(self):
        self.assertEqual(validate_name("  Android   Main "), "Android Main")

    def test_rejects_short_or_invalid_name(self):
        for name in ("A", "../escape", "máy ảo", "bad/name", ""):
            with self.subTest(name=name):
                with self.assertRaises(ManagerError):
                    validate_name(name)

    def test_maps_supported_android_images(self):
        self.assertEqual(image_for_version("15"), "redroid/redroid:15.0.0_64only-latest")
        self.assertEqual(image_for_version("16"), "redroid/redroid:16.0.0_64only-latest")

    def test_rejects_unknown_android_version(self):
        with self.assertRaises(ManagerError):
            image_for_version("99")

    def test_each_instance_gets_three_distinct_binder_nodes(self):
        self.assertEqual(binder_triplet(0), ("/dev/binder1", "/dev/hwbinder1", "/dev/vndbinder1"))
        self.assertEqual(binder_triplet(1), ("/dev/binder2", "/dev/hwbinder2", "/dev/vndbinder2"))
        all_devices = {device for slot in range(MAX_BINDER_SLOTS) for device in binder_triplet(slot)}
        self.assertEqual(len(all_devices), 18)
        self.assertEqual(len([d for d in all_devices if "binder" in d]), 18)

    def test_rejects_binder_slot_out_of_range(self):
        with self.assertRaises(ManagerError):
            binder_triplet(MAX_BINDER_SLOTS)


if __name__ == "__main__":
    unittest.main()
