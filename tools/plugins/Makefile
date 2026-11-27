# Uniwersalny Makefile do pakowania zewnętrznych wtyczek pogody (.wplug) bez Gradle.
# Automatycznie wykrywa każdy podkatalog zawierający manifest.json.

SHELL := /bin/sh
PYTHON ?= python3

OUT_DIR ?= ../../build/plugins
OUT ?=
VERSION ?=
DISPLAY_NAME ?=
DEFAULTS ?=
ALLOW_USER_EDIT ?=
API_KEY ?=
API_TOKEN ?=

PLUGINS := $(sort $(patsubst %/manifest.json,%,$(wildcard */manifest.json)))

BUILD_GOALS := $(filter $(PLUGINS) all,$(MAKECMDGOALS))
ifneq ($(strip $(OUT)),)
ifneq ($(or $(filter all,$(BUILD_GOALS)),$(word 2,$(BUILD_GOALS))),)
$(error Błąd: zmienna OUT=... dotyczy pojedynczej wtyczki; dla wielu wtyczek użyj OUT_DIR=...)
endif
endif

define LIST_SCRIPT
import json
from pathlib import Path
import sys

plugins = sys.argv[1:]
if not plugins:
    print("  (brak wtyczek z plikiem manifest.json)")
    sys.exit(0)

width = max(len(p) for p in plugins)
for name in plugins:
    manifest_path = Path(name) / "manifest.json"
    try:
        m = json.loads(manifest_path.read_text(encoding="utf-8"))
        pid = m.get("id", name)
        ver = m.get("version", "?")
        title = m.get("displayName", "")
        print(f"  {name:<{width}}  {title} ({pid}@{ver})")
    except Exception as exc:
        print(f"  {name:<{width}}  [błąd manifest.json: {exc}]")
endef
export LIST_SCRIPT

define PACK_SCRIPT
import json
import os
from pathlib import Path
import sys
import zipfile

plugin_dir = Path(sys.argv[1]).resolve()
manifest_path = plugin_dir / "manifest.json"
if not manifest_path.is_file():
    sys.exit(f"Błąd: brak pliku manifest.json w {plugin_dir}")

manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
if manifest.get("pluginApiVersion") != 1:
    sys.exit(f"Błąd: nieobsługiwane pluginApiVersion={manifest.get('pluginApiVersion')} w {manifest_path}")

version_override = os.environ.get("PLUGIN_VERSION", "").strip()
display_name_override = os.environ.get("PLUGIN_DISPLAY_NAME", "").strip()
defaults_override = os.environ.get("PLUGIN_DEFAULTS", "").strip()
allow_user_edit_raw = os.environ.get("PLUGIN_ALLOW_USER_EDIT", "").strip()
api_key_override = os.environ.get("PLUGIN_API_KEY", "").strip()
api_token_override = os.environ.get("PLUGIN_API_TOKEN", "").strip()
out_file_raw = os.environ.get("PLUGIN_OUT", "").strip()
out_dir_raw = os.environ.get("PLUGIN_OUT_DIR", "../../build/plugins").strip() or "../../build/plugins"

if version_override:
    manifest["version"] = version_override
if display_name_override:
    manifest["displayName"] = display_name_override

plugin_id = str(manifest.get("id", "")).strip()
version = str(manifest.get("version", "")).strip()
display_name = str(manifest.get("displayName", "")).strip()
entry_rel = str(manifest.get("entry") or "plugin.js").strip() or "plugin.js"

if not plugin_id or not version or not display_name:
    sys.exit("Błąd: manifest.json musi zawierać niepuste pola id, version i displayName")

entry_path = plugin_dir / entry_rel
if not entry_path.is_file() or not entry_path.read_text(encoding="utf-8").strip():
    sys.exit(f"Błąd: brak niepustego skryptu wejściowego '{entry_rel}' w {plugin_dir}")

if allow_user_edit_raw and allow_user_edit_raw not in ("true", "false"):
    sys.exit(f"Błąd: nieprawidłowa wartość ALLOW_USER_EDIT='{allow_user_edit_raw}' (oczekiwano true lub false)")

defaults_source = Path(defaults_override) if defaults_override else (plugin_dir / "defaults.json")
if defaults_override and not defaults_source.is_file():
    sys.exit(f"Błąd: brak pliku defaults.json pod ścieżką {defaults_source}")

has_defaults_override = bool(allow_user_edit_raw or api_key_override or api_token_override)
if defaults_source.is_file():
    defaults = json.loads(defaults_source.read_text(encoding="utf-8"))
elif has_defaults_override:
    defaults = {}
else:
    defaults = None

if defaults is not None:
    if allow_user_edit_raw:
        defaults["allowUserEdit"] = allow_user_edit_raw == "true"
    if api_key_override:
        defaults.setdefault("values", {})["api_key"] = api_key_override
    if api_token_override:
        defaults.setdefault("values", {})["apiToken"] = api_token_override

entries: dict[str, bytes] = {}
entries["manifest.json"] = (json.dumps(manifest, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
if defaults is not None:
    entries["defaults.json"] = (json.dumps(defaults, ensure_ascii=False, indent=2) + "\n").encode("utf-8")

for path in sorted(plugin_dir.rglob("*")):
    if not path.is_file():
        continue
    rel_parts = path.relative_to(plugin_dir).parts
    if any(part.startswith(".") for part in rel_parts):
        continue
    if path.suffix.lower() not in (".js", ".mjs"):
        continue
    entries[path.relative_to(plugin_dir).as_posix()] = path.read_bytes()

normalized_entry = entry_path.relative_to(plugin_dir).as_posix()
if normalized_entry not in entries:
    entries[normalized_entry] = entry_path.read_bytes()

out_path = Path(out_file_raw) if out_file_raw else (Path(out_dir_raw) / f"{plugin_id}-{version}.wplug")
out_path.parent.mkdir(parents=True, exist_ok=True)

with zipfile.ZipFile(out_path, "w", compression=zipfile.ZIP_DEFLATED) as zf:
    for rel_name in sorted(entries.keys()):
        info = zipfile.ZipInfo(filename=rel_name, date_time=(1980, 1, 1, 0, 0, 0))
        info.compress_type = zipfile.ZIP_DEFLATED
        zf.writestr(info, entries[rel_name])

print(f"Zapisano {out_path} ({out_path.stat().st_size} B) [{plugin_id}@{version}]")
endef
export PACK_SCRIPT

.DEFAULT_GOAL := help
.PHONY: help list all clean $(PLUGINS)

help:
	@printf '%s\n' \
		'Budowanie zewnętrznych wtyczek pogody (.wplug)' \
		'' \
		'Użycie:' \
		'  make                        Wyświetla tę informację i listę wtyczek' \
		'  make all                    Buduje wszystkie dostępne wtyczki' \
		'  make <wtyczka> [...]        Buduje wybrane wtyczki (np. make demo)' \
		'  make list                   Wypisuje listę wykrytych wtyczek' \
		'  make clean                  Usuwa pliki *.wplug z OUT_DIR' \
		'' \
		'Dostępne wtyczki:'
	@$(PYTHON) -c "$$LIST_SCRIPT" $(PLUGINS)
	@printf '%s\n' \
		'' \
		'Opcjonalne parametry (zmienne Make):' \
		'  OUT_DIR=<katalog>           Katalog wyjściowy (domyślnie: $(OUT_DIR))' \
		'  OUT=<plik.wplug>            Dokładna ścieżka wyjściowa (dla jednej wtyczki)' \
		'  VERSION=<ver>               Nadpisuje pole version w manifest.json' \
		'  DISPLAY_NAME=<nazwa>        Nadpisuje pole displayName w manifest.json' \
		'  DEFAULTS=<plik.json>        Podmienia defaults.json wskazanym plikiem' \
		'  ALLOW_USER_EDIT=true|false  Nadpisuje allowUserEdit w defaults.json' \
		'  API_KEY=<klucz>             Nadpisuje values.api_key w defaults.json' \
		'  API_TOKEN=<token>           Nadpisuje values.apiToken w defaults.json' \
		'' \
		'Przykłady:' \
		'  make all' \
		'  make demo' \
		'  make demo VERSION=1.1.0 ALLOW_USER_EDIT=false' \
		'  make demo OUT=/tmp/demo-custom.wplug' \
		'  make -C tools/plugins all OUT_DIR=/tmp/wplugs'

list:
	@$(PYTHON) -c "$$LIST_SCRIPT" $(PLUGINS)

all: $(PLUGINS)

$(PLUGINS):
	@PLUGIN_OUT_DIR="$(OUT_DIR)" \
	PLUGIN_OUT="$(OUT)" \
	PLUGIN_VERSION="$(VERSION)" \
	PLUGIN_DISPLAY_NAME="$(DISPLAY_NAME)" \
	PLUGIN_DEFAULTS="$(DEFAULTS)" \
	PLUGIN_ALLOW_USER_EDIT="$(ALLOW_USER_EDIT)" \
	PLUGIN_API_KEY="$(API_KEY)" \
	PLUGIN_API_TOKEN="$(API_TOKEN)" \
	$(PYTHON) -c "$$PACK_SCRIPT" "$@"

clean:
	@rm -f "$(OUT_DIR)"/*.wplug
	@printf 'Wyczyszczono %s/*.wplug\n' "$(OUT_DIR)"
