from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import app


def test_health_route_exists():
    assert any(route.path == "/api/health" for route in app.app.routes)


def test_password_digest_is_salted():
    salt = "11" * 16
    first = app.password_digest("correct horse battery", salt)
    second = app.password_digest("correct horse battery", salt)
    assert first == second
    assert first != app.password_digest("different password", salt)


def test_server_ports_are_distinct():
    assert app.SETTINGS["server_port"] != app.SETTINGS["bedrock_port"]


def test_local_ip_helper_returns_a_list():
    assert isinstance(app.local_ipv4(), list)
