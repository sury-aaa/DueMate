import logging

from extract_assignments import main
from phone_sync import launch


if __name__ == "__main__":
    main(structured=True)
    try:
        launch()
    except Exception:
        logging.warning("Phone sharing could not start. Local sync succeeded.")
