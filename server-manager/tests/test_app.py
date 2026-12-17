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


def test_latest_java_requirement_is_java_25():
    original = app.SETTINGS.get("game_version")
    try:
        app.SETTINGS["game_version"] = "latest"
        assert app.required_java_major() == 25
    finally:
        app.SETTINGS["game_version"] = original


def test_java_requirements_respect_minecraft_patch_versions():
    original = app.SETTINGS.get("game_version")
    try:
        app.SETTINGS["game_version"] = "1.20.4"
        assert app.required_java_major() == 17
        app.SETTINGS["game_version"] = "1.20.5"
        assert app.required_java_major() == 21
        app.SETTINGS["game_version"] = "1.21.11"
        assert app.required_java_major() == 21
        app.SETTINGS["game_version"] = "26.3"
        assert app.required_java_major() == 25
    finally:
        app.SETTINGS["game_version"] = original


def test_java_max_players_setting_is_accepted():
    assert app.SettingsBody(max_players=2_147_483_647).max_players == 2_147_483_647
