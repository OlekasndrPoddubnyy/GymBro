# Manda codice Python all'editor di Unreal aperto (esecuzione remota, solo 127.0.0.1).
# Uso: ue.sh file.py [argomenti...]   oppure   ue.sh -c "print(unreal.SystemLibrary.get_engine_version())"
import os, sys, time
sys.path.insert(0, os.environ["UE_PY"])
import remote_execution as re

args = sys.argv[1:]
if args[0] == "-c":
    comando, modo = args[1], re.MODE_EXEC_FILE
else:
    percorso = os.path.abspath(args[0]).replace("\\", "/")
    with open(percorso, encoding="utf-8") as f:
        testo = f.read()
    # lo script arriva come testo: __file__ e sys.argv come se fosse lanciato da file
    comando = f"import sys\n__file__ = {percorso!r}\nsys.argv = {[percorso] + args[1:]!r}\n" + testo
    modo = re.MODE_EXEC_FILE

r = re.RemoteExecution()
r.start()
try:
    for _ in range(50):
        if r.remote_nodes:
            break
        time.sleep(.2)
    if not r.remote_nodes:
        sys.exit("Nessun editor Unreal trovato: e' aperto con l'esecuzione remota attiva?")
    r.open_command_connection(r.remote_nodes[0]["node_id"])
    esito = r.run_command(comando, unattended=True, exec_mode=modo)
    for riga in esito.get("output", []):
        print(riga.get("output", "").rstrip())
    if not esito.get("success"):
        print("ERRORE:", esito.get("result"))
        sys.exit(1)
finally:
    r.stop()
