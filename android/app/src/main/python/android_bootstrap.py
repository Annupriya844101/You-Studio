from pathlib import Path
import sys
import threading

_server = None
_thread = None

def start_server(app_files_dir):
    global _server, _thread
    studio_root = Path(app_files_dir) / "studio" / "prototype"
    if not (studio_root / "server.py").is_file():
        raise RuntimeError("You Studio source bundle is missing.")
    root = str(studio_root)
    if root not in sys.path:
        sys.path.insert(0, root)

    import server
    if _server is not None:
        return True

    _server = server.LocalHTTPServer(("127.0.0.1", 8765), server.Handler)
    _server.local_imports = {}
    threading.Thread(target=server.index_library, name="YouStudioLibrary", daemon=True).start()
    _thread = threading.Thread(target=_server.serve_forever, name="YouStudioHTTP", daemon=True)
    _thread.start()
    return True

def stop_server():
    global _server
    if _server is not None:
        _server.shutdown()
        _server.server_close()
        _server = None
    return True
