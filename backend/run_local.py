"""Run the SAM API locally while keeping the Gemini key out of command arguments."""

import argparse
import json
import subprocess
import tempfile
from pathlib import Path

from dotenv import dotenv_values


BACKEND_DIR = Path(__file__).resolve().parent


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=3000)
    args = parser.parse_args()

    configuration = dotenv_values(BACKEND_DIR / ".env")
    api_key = (configuration.get("GEMINI_API_KEY") or "").strip()
    if not api_key:
        raise SystemExit("Set GEMINI_API_KEY in backend/.env before starting the local API.")

    environment = {
        "ExtractFunction": {
            "AI_PROVIDER": configuration.get("AI_PROVIDER") or "gemini",
            "GEMINI_API_KEY": api_key,
            "GEMINI_MODEL": configuration.get("GEMINI_MODEL") or "gemini-2.5-flash",
        }
    }

    with tempfile.TemporaryDirectory(prefix="deadline-dost-sam-") as temp_dir:
        env_file = Path(temp_dir) / "env.json"
        env_file.write_text(json.dumps(environment), encoding="utf-8")
        subprocess.run(
            [
                "sam",
                "local",
                "start-api",
                "--template-file",
                str(BACKEND_DIR / "template.yaml"),
                "--env-vars",
                str(env_file),
                "--port",
                str(args.port),
            ],
            cwd=BACKEND_DIR,
            check=True,
        )


if __name__ == "__main__":
    main()
