import logging
import sys
from pathlib import Path

from extract_assignments import main
from phone_sync import launch


if __name__ == "__main__":
    if sys.stdout is None:
        logs = Path(__file__).resolve().parent / "logs"
        logs.mkdir(exist_ok=True)
        logging.basicConfig(filename=logs / "refresh.log", level=logging.INFO,
                            format="%(asctime)s %(levelname)s %(message)s")
    main(structured=True)
    try:
        launch()
    except Exception:
        logging.warning("Phone sharing could not start. Local sync succeeded.")
