"""Keep Playwright diagnostics and authentication redirects out of logs."""
import os
import sys


def protect_output():
    os.environ.pop("DEBUG", None)
    os.environ.pop("PWDEBUG", None)

    def report_error(kind, error, traceback):
        print(f"Browser operation failed ({kind.__name__}). Check Chrome and Teams sign-in.", file=sys.stderr)

    sys.excepthook = report_error
