import os
import threading
from pathlib import Path
from werkzeug.serving import make_server

_server = None
_server_thread = None
_lock = threading.Lock()


def start(files_dir):
    global _server, _server_thread

    with _lock:
        if _server is not None:
            return "already-running"

        root = Path(files_dir)
        data_dir = root / "dream_data"
        data_dir.mkdir(parents=True, exist_ok=True)

        secret_file = data_dir / "flask_secret.txt"
        if secret_file.exists():
            secret = secret_file.read_text(encoding="utf-8").strip()
        else:
            import secrets
            secret = secrets.token_hex(32)
            secret_file.write_text(secret, encoding="utf-8")

        os.environ["DREAM_DATA_DIR"] = str(data_dir)
        os.environ["DREAM_TEMPLATE_DIR"] = str(root / "templates")
        os.environ["DREAM_STATIC_DIR"] = str(root / "static")
        os.environ["FLASK_SECRET_KEY"] = secret
        os.environ["FLASK_ENV"] = "production"
        os.environ.setdefault(
            "DREAM_RENDER_BASE_URL",
            "https://dream-ai-1-r9is.onrender.com"
        )

        import app as dream_app

        # Local HTTP loopback needs a non-secure session cookie.
        dream_app.app.config["SESSION_COOKIE_SECURE"] = False

        _server = make_server(
            "127.0.0.1", 5000, dream_app.app, threaded=True
        )
        _server_thread = threading.Thread(
            target=_server.serve_forever,
            name="DREAM-Flask",
            daemon=True
        )
        _server_thread.start()

    return "started"
