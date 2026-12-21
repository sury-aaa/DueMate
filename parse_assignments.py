import hashlib
import json
import msvcrt
from contextlib import contextmanager
import logging
import re
from datetime import date, datetime, timedelta
from pathlib import Path
from tempfile import NamedTemporaryFile

BASE = Path(__file__).resolve().parent
INPUT = BASE / "assignments.json"
OUTPUT = BASE / "structured_assignments.json"
CATEGORIES = {"Upcoming": "upcoming", "Past due": "past_due", "Completed": "completed"}
MONTHS = "January February March April May June July August September October November December".split()
MONTH = "|".join(m[:3] + "(?:" + m[3:] + ")?" for m in MONTHS)
DAY = r"\d{1,2}(?:st|nd|rd|th)?"
WEEK = r"(?:Mon|Tues|Wednes|Thurs|Fri|Satur|Sun)day"
HEADER = re.compile(
    rf"(?:(?:{WEEK}),?\s+)?(?:({MONTH})\s+({DAY})|({DAY})\s+({MONTH}))(?:,?\s+(\d{{4}}))?", re.I
)
MARKER = re.compile(r"(Due|Past due|Overdue|Submitted)\s+(?:on\s+)?(?:(.+?)\s+at\s+|at\s+)?((?:[01]?\d|2[0-3]):[0-5]\d(?:\s*[AP]M)?)", re.I)
POINTS = re.compile(r"(\d+(?:\.\d+)?) points?", re.I)
EMPTY = {
    "Upcoming": r"no (?:upcoming )?assignments(?: due)?|nothing due|you're all caught up",
    "Past due": r"no (?:past[\W_]+due|overdue|late) assignments|no assignments past due|you're all caught up",
    "Completed": r"no completed assignments(?: yet)?|you haven't completed any assignments yet",
}


def parse_date(text, today, category):
    relative = {"today": 0, "tomorrow": 1, "yesterday": -1}
    if text.lower() in relative:
        return today + timedelta(days=relative[text.lower()])
    match = HEADER.fullmatch(text)
    if not match:
        return None
    a, b, c, d, year = match.groups()
    month = next(i for i, m in enumerate(MONTHS, 1) if m.lower().startswith((a or d).lower()))
    day = int(re.match(r"\d+", b or c)[0])
    if year:
        return date(int(year), month, day)
    delta = 1 if category == "Upcoming" else -1
    for offset in range(9):
        try:
            candidate = date(today.year + delta * offset, month, day)
        except ValueError:
            continue
        if (candidate - today).days * delta >= 0:
            return candidate
    raise ValueError("Invalid date heading")


def is_empty(text, category):
    return any(re.fullmatch(r"(?:there are |you have )?(?:" + EMPTY[category] + r")(?: right now)?[.!]?",
                            re.sub(r"^[^\w]+|[^\w]+$", "", " ".join(line.split())).replace("’", "'"), re.I)
               for line in text.splitlines())


def parse_category(text, category, today):
    lines = [" ".join(s.split()) for s in text.splitlines() if s.strip()]
    rows = []
    group = None
    for i, line in enumerate(lines):
        heading = parse_date(line, today, category)
        if heading:
            group = heading
            continue
        marker = MARKER.fullmatch(line)
        if not marker:
            if re.match(r"^(?:Due|Submitted|Overdue|Past due) at\b", line, re.I):
                raise ValueError("Malformed assignment time")
            continue
        action, inline, time = marker.groups()
        submitted = action.lower() == "submitted"
        if submitted != (category == "Completed"):
            raise ValueError("Unexpected assignment category")
        when = parse_date(inline.rstrip(","), today, category) if inline else group
        title = lines[i-1] if i else ""
        if (not when or not title or title in CATEGORIES or title == "Assignments"
                or re.fullmatch(WEEK, title) or parse_date(title, today, category)
                or MARKER.fullmatch(title) or POINTS.fullmatch(title)):
            raise ValueError("Missing assignment title or date")
        tail = lines[i+1:i+3]
        subject = tail[0] if tail else None
        if subject and (subject in CATEGORIES or subject == "Turned in"
                        or POINTS.fullmatch(subject) or parse_date(subject, today, category)
                        or re.fullmatch(WEEK, subject) or MARKER.fullmatch(subject)
                        or len(tail) == 2 and MARKER.fullmatch(tail[1])):
            subject = None
        extra = next(iter(tail[int(subject is not None):]), "")
        row = dict(title=title, subject=subject, status=CATEGORIES[category])
        if submitted:
            row.update(date_group=when.isoformat(), submitted_time=time,
                       status="turned_in" if extra == "Turned in" else "completed_category")
        else:
            points = POINTS.fullmatch(extra)
            row.update(due_date=when.isoformat(), due_time=time,
                       points=float(points[1]) if points else None)
        rows.append(row)
    if not rows and not is_empty(text, category):
        raise ValueError("No recognized assignments or empty message")
    return rows


def parse_capture(raw):
    today = datetime.fromisoformat(raw["last_synced"]).date()
    result = {"schema_version": 1, "last_synced": raw["last_synced"]}
    for name, key in CATEGORIES.items():
        section = raw["categories"][name]
        if section["status"] == "empty" and section["content"] == []:
            result[key] = []
            continue
        if section["status"] != "captured":
            raise ValueError(f"{name} unavailable")
        text = "\n".join(item["text"] for item in section["content"])
        try:
            result[key] = parse_category(text, name, today)
        except ValueError as exc:
            raise ValueError(f"{name} parsing failed") from exc
        unique = {}
        for row in result[key]:
            clock = row.get("due_time") or row["submitted_time"]
            clock = re.sub(r"\s+", "", clock.upper())
            fmt = "%I:%M%p" if clock.endswith("M") else "%H:%M"
            time = datetime.strptime(clock, fmt).strftime("%H:%M")
            day = row.get("due_date") or row["date_group"]
            row["local_due_at" if "due_date" in row else "local_submitted_at"] = f"{day}T{time}"
            identity = [row["title"], row["subject"], day, time, "due_date" in row]
            encoded = json.dumps(identity, ensure_ascii=False).encode("utf-8")
            identifier = hashlib.sha256(encoded).hexdigest()
            row["id"] = identifier
            if identifier in unique and unique[identifier] != row:
                raise ValueError("Conflicting assignment records")
            unique[identifier] = row
        result[key] = list(unique.values())
    return result


def save_json(path, data):
    payload = json.dumps(data, indent=2, ensure_ascii=False)
    with NamedTemporaryFile(dir=path.parent, delete=False) as temp:
        staged = Path(temp.name)
    try:
        staged.write_text(payload, encoding="utf-8")
        staged.replace(path)
    finally:
        staged.unlink(missing_ok=True)


def recover(raw_path, parsed_path):
    journal = raw_path.with_suffix(".rollback")
    if not journal.exists():
        return
    previous = json.loads(journal.read_text(encoding="utf-8"))
    for path, data in zip((raw_path, parsed_path), previous, strict=True):
        if data is None:
            path.unlink(missing_ok=True)
        elif not path.exists() or path.read_bytes() != bytes.fromhex(data):
            with NamedTemporaryFile(dir=path.parent, delete=False) as temp:
                staged = Path(temp.name)
            try:
                staged.write_bytes(bytes.fromhex(data))
                staged.replace(path)
            finally:
                staged.unlink(missing_ok=True)
    journal.unlink()
    logging.warning("Recovered previous snapshot after incomplete save")


@contextmanager
def sync_lock(raw_path, parsed_path):
    with raw_path.with_suffix(".lock").open("a+b") as lock:
        lock.seek(0)
        try:
            msvcrt.locking(lock.fileno(), msvcrt.LK_NBLCK, 1)
        except OSError:
            logging.error("Cannot acquire sync lock. Another refresh may be running.")
            raise
        recover(raw_path, parsed_path)
        yield


def save_pair(raw_path, parsed_path, raw, parsed):
    journal = raw_path.with_suffix(".rollback")
    previous = [p.read_bytes().hex() if p.exists() else None for p in (raw_path, parsed_path)]
    save_json(journal, previous)
    try:
        save_json(raw_path, raw)
        save_json(parsed_path, parsed)
        journal.unlink()
    except Exception:
        recover(raw_path, parsed_path)
        raise


def main():
    try:
        with sync_lock(INPUT, OUTPUT):
            save_json(OUTPUT, parse_capture(json.loads(INPUT.read_text(encoding="utf-8"))))
    except Exception as exc:
        logging.error("Parse failed (%s). Check capture format and category states.", type(exc).__name__)
        raise SystemExit(1) from None


if __name__ == "__main__":
    main()
