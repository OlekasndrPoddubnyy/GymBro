#!/usr/bin/env bash
# Esegue codice Python nell'editor di Unreal aperto. Vedi ue.py.
UE="${UE:-/d/Program Files/Epic Games/UE_5.8}"
export UE_PY="$UE/Engine/Plugins/Experimental/PythonScriptPlugin/Content/Python"
exec "$UE/Engine/Binaries/ThirdParty/Python3/Win64/python.exe" "$(dirname "$0")/ue.py" "$@"
