import os
import tempfile
import unittest
from pathlib import Path

from app.storage import NAMESPACES, UnsafePath, safe_path


class StoragePathTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        os.environ["ADRBOX_DATA_DIR"] = self.temp.name
        # safe_path uses the module-level DATA_ROOT; tests validate traversal rules.
        self.base = Path(self.temp.name)

    def tearDown(self):
        self.temp.cleanup()

    def test_known_namespaces(self):
        self.assertIn("instances", NAMESPACES)
        self.assertIn("backups", NAMESPACES)

    def test_reject_parent_traversal(self):
        with self.assertRaises(UnsafePath):
            safe_path("instances", "../../outside.txt")

    def test_reject_unknown_namespace(self):
        with self.assertRaises(UnsafePath):
            safe_path("private", "file.bin")


if __name__ == "__main__":
    unittest.main()
