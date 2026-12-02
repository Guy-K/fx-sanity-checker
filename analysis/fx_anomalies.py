"""Flag unusual daily moves in an FX pair's ECB reference rates.

Run from this directory:

    python -m fx_anomalies --pair EURGBP --days 90

The rates are the ECB reference, published once per working day, not a live price.
A day is one published observation. The log return is against the previous
published rate, so a Monday includes the weekend. The z-score uses the sample
mean and sample standard deviation of those returns, including the day itself.
A day is printed when the absolute z-score is above the threshold (default 3).
"""

from __future__ import annotations

import argparse
import http.client
import json
import math
import re
import statistics
import sys
import urllib.error
import urllib.parse
import urllib.request
from collections.abc import Callable, Sequence
from dataclasses import dataclass
from datetime import UTC, date, datetime, timedelta
from typing import TextIO

FRANKFURTER_BASE_URL = "https://api.frankfurter.dev/v1"
TIMEOUT_SECONDS = 5.0
MAX_BODY_BYTES = 1_000_000
MAX_DAYS = 99_999
DEFAULT_THRESHOLD = 3.0
MIN_OBSERVATIONS = 3

# Currencies published by Frankfurter v1 (ECB), from GET /v1/currencies on 2 Dec 2026.
ECB_CURRENCIES = frozenset(
    {
        "AUD",
        "BRL",
        "CAD",
        "CHF",
        "CNY",
        "CZK",
        "DKK",
        "EUR",
        "GBP",
        "HKD",
        "HUF",
        "IDR",
        "ILS",
        "INR",
        "ISK",
        "JPY",
        "KRW",
        "MXN",
        "MYR",
        "NOK",
        "NZD",
        "PHP",
        "PLN",
        "RON",
        "SEK",
        "SGD",
        "THB",
        "TRY",
        "USD",
        "ZAR",
    }
)

_DATE = re.compile(r"\d{4}-\d{2}-\d{2}")
_UrlOpener = Callable[..., object]


class SeriesError(Exception):
    """A failure whose message is safe to show. It carries no upstream body."""


@dataclass(frozen=True)
class CurrencyPair:
    base: str
    quote: str

    def __post_init__(self) -> None:
        for code in (self.base, self.quote):
            if code not in ECB_CURRENCIES:
                raise SeriesError(f"Unknown currency: {code}")
        if self.base == self.quote:
            raise SeriesError("Currencies in a pair must differ")


@dataclass(frozen=True)
class Observation:
    day: date
    rate: float


@dataclass(frozen=True)
class DailyMove:
    day: date
    log_return: float
    z_score: float


def parse_pair(text: str) -> CurrencyPair:
    if not isinstance(text, str) or text.strip() == "":
        raise SeriesError("Currency pair is required")
    normalized = text.upper()
    if len(normalized) == 6 and "/" not in normalized:
        base, quote = normalized[:3], normalized[3:]
    elif len(normalized) == 7 and normalized[3] == "/":
        base, quote = normalized[:3], normalized[4:]
    else:
        raise SeriesError("Currency pair must look like EURGBP or EUR/GBP")
    return CurrencyPair(base, quote)


def lookback(end: date, days: int) -> tuple[date, date]:
    if isinstance(days, bool) or not isinstance(days, int) or not 1 <= days <= MAX_DAYS:
        raise SeriesError(f"days must be a whole number from 1 to {MAX_DAYS}.")
    return end - timedelta(days=days), end


def series_url(pair: CurrencyPair, *, start: date, end: date) -> str:
    query = urllib.parse.urlencode({"base": pair.base, "symbols": pair.quote})
    return f"{FRANKFURTER_BASE_URL}/{start.isoformat()}..{end.isoformat()}?{query}"


def fetch_body(
    url: str,
    *,
    timeout: float = TIMEOUT_SECONDS,
    opener: _UrlOpener | None = None,
) -> bytes:
    """Fetch one Frankfurter response. The host is fixed; the opener is for tests."""
    if not math.isfinite(timeout) or timeout <= 0:
        raise SeriesError("The Frankfurter request needs a positive timeout.")
    _require_frankfurter_url(url)
    open_url = _frankfurter_opener().open if opener is None else opener
    request = urllib.request.Request(
        url,
        method="GET",
        headers={"Accept": "application/json", "User-Agent": "fx-sanity-checker"},
    )
    try:
        with open_url(request, timeout=timeout) as response:
            return _read_capped(response)
    except TimeoutError:
        raise SeriesError("Frankfurter did not respond in time.") from None
    except urllib.error.HTTPError as exc:
        raise SeriesError(f"Frankfurter returned HTTP {exc.code}.") from None
    except urllib.error.URLError as exc:
        if isinstance(exc.reason, TimeoutError):
            raise SeriesError("Frankfurter did not respond in time.") from None
        raise SeriesError("Frankfurter could not be reached.") from None
    except (http.client.HTTPException, OSError):
        raise SeriesError(
            "Frankfurter returned a response that could not be read."
        ) from None


def parse_series(body: bytes, pair: CurrencyPair) -> list[Observation]:
    payload = _decode_payload(body)
    _require_unit_amount(payload)
    if payload.get("base") != pair.base:
        raise SeriesError("Frankfurter returned rates for a different base.")
    raw_rates = payload.get("rates")
    if not isinstance(raw_rates, dict):
        raise SeriesError("Frankfurter returned data in an unexpected shape.")
    if len(raw_rates) == 0:
        raise SeriesError("Frankfurter returned no rates.")
    observations: list[Observation] = []
    for key, day_rates in raw_rates.items():
        observations.append(_observation(key, day_rates, pair.quote))
    observations.sort(key=lambda item: item.day)
    return observations


def daily_moves(observations: Sequence[Observation]) -> list[DailyMove]:
    """Log returns and sample z-scores between successive published rates."""
    ordered = sorted(observations, key=lambda item: item.day)
    if len({item.day for item in ordered}) != len(ordered):
        raise SeriesError("Frankfurter returned more than one rate for a date.")
    if any(not _positive_rate(item.rate) for item in ordered):
        raise SeriesError("Frankfurter returned a rate that is not a positive number.")
    if len(ordered) < MIN_OBSERVATIONS:
        return []
    log_returns = [
        math.log(ordered[index].rate / ordered[index - 1].rate)
        for index in range(1, len(ordered))
    ]
    centre = statistics.mean(log_returns)
    spread = statistics.stdev(log_returns)
    moves: list[DailyMove] = []
    for observation, log_return in zip(ordered[1:], log_returns, strict=True):
        z_score = 0.0 if spread == 0 else (log_return - centre) / spread
        moves.append(DailyMove(observation.day, log_return, z_score))
    return moves


def select_anomalies(
    moves: Sequence[DailyMove], *, threshold: float
) -> list[DailyMove]:
    if (
        isinstance(threshold, bool)
        or not isinstance(threshold, (int, float))
        or not math.isfinite(threshold)
        or threshold < 0
    ):
        raise SeriesError("threshold must be zero or positive.")
    return [move for move in moves if abs(move.z_score) > threshold]


def format_report(
    pair: CurrencyPair,
    flagged: Sequence[DailyMove],
    *,
    threshold: float,
    observation_count: int,
) -> str:
    lines = [f"{pair.base}{pair.quote} threshold={format(threshold, 'g')}"]
    if observation_count < MIN_OBSERVATIONS:
        lines.append("not enough rates to score moves")
    elif not flagged:
        lines.append("no unusual moves")
    else:
        for move in sorted(flagged, key=lambda item: item.day):
            lines.append(
                f"{move.day.isoformat()} "
                f"log_return={move.log_return:.6f} z={move.z_score:.6f}"
            )
    return "\n".join(lines)


def main(
    argv: list[str] | None = None,
    *,
    opener: _UrlOpener | None = None,
    today: date | None = None,
    stdout: TextIO | None = None,
    stderr: TextIO | None = None,
) -> int:
    out = sys.stdout if stdout is None else stdout
    err = sys.stderr if stderr is None else stderr
    args = _parser().parse_args(argv)
    end = datetime.now(UTC).date() if today is None else today
    try:
        report = run(
            parse_pair(args.pair),
            days=args.days,
            threshold=args.threshold,
            end=end,
            opener=opener,
        )
    except SeriesError as exc:
        print(exc, file=err)
        return 1
    print(report, file=out)
    return 0


def run(
    pair: CurrencyPair,
    *,
    days: int,
    threshold: float,
    end: date,
    opener: _UrlOpener | None = None,
) -> str:
    start, finish = lookback(end, days)
    body = fetch_body(series_url(pair, start=start, end=finish), opener=opener)
    observations = parse_series(body, pair)
    flagged = select_anomalies(daily_moves(observations), threshold=threshold)
    return format_report(
        pair,
        flagged,
        threshold=threshold,
        observation_count=len(observations),
    )


def _parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="fx_anomalies",
        description=(
            "Flag days when an FX pair's daily log return has an absolute z-score "
            "above the threshold. Rates are ECB reference rates from Frankfurter, "
            "published once per working day, not a live price."
        ),
    )
    parser.add_argument(
        "--pair",
        required=True,
        help="Currency pair, such as EURGBP or EUR/GBP.",
    )
    parser.add_argument(
        "--days",
        required=True,
        type=_argument(parse_days),
        help=f"Lookback in calendar days, from 1 to {MAX_DAYS}.",
    )
    parser.add_argument(
        "--threshold",
        default=DEFAULT_THRESHOLD,
        type=_argument(parse_threshold),
        help="Flag a day when the absolute z-score is above this value. Default: 3.",
    )
    return parser


def parse_days(text: str) -> int:
    if (
        not isinstance(text, str)
        or not text.isascii()
        or not text.isdigit()
        or text[0] == "0"
    ):
        raise SeriesError(f"days must be a whole number from 1 to {MAX_DAYS}.")
    days = int(text)
    if days > MAX_DAYS:
        raise SeriesError(f"days must be a whole number from 1 to {MAX_DAYS}.")
    return days


def parse_threshold(text: str) -> float:
    if not isinstance(text, str) or text == "" or text.strip() != text:
        raise SeriesError("threshold must be zero or positive.")
    try:
        value = float(text)
    except ValueError:
        raise SeriesError("threshold must be zero or positive.") from None
    if not math.isfinite(value) or value < 0:
        raise SeriesError("threshold must be zero or positive.")
    return value


def _argument(parse: Callable[[str], object]) -> Callable[[str], object]:
    def convert(text: str) -> object:
        try:
            return parse(text)
        except SeriesError as exc:
            raise argparse.ArgumentTypeError(str(exc)) from None

    return convert


class _RefuseRedirects(urllib.request.HTTPRedirectHandler):
    """A 3xx is another request. Do not send it, and do not read its body."""

    def http_error_302(
        self,
        req: object,
        fp: object,
        code: object,
        msg: object,
        headers: object,
    ) -> None:
        raise SeriesError("Frankfurter redirected the rate request.")

    http_error_301 = http_error_303 = http_error_307 = http_error_308 = http_error_302


def _frankfurter_opener() -> urllib.request.OpenerDirector:
    return urllib.request.build_opener(_RefuseRedirects)


def _require_frankfurter_url(url: str) -> None:
    parsed = urllib.parse.urlsplit(url)
    expected = urllib.parse.urlsplit(FRANKFURTER_BASE_URL)
    path_ok = parsed.path == expected.path or parsed.path.startswith(
        f"{expected.path}/"
    )
    if (
        parsed.scheme != "https"
        or parsed.netloc != expected.netloc
        or not path_ok
        or parsed.username is not None
        or parsed.password is not None
    ):
        raise SeriesError("The rate request URL is not the Frankfurter API.")


def _read_capped(response: object) -> bytes:
    read = getattr(response, "read", None)
    if not callable(read):
        raise SeriesError("Frankfurter returned data that is not valid JSON.")
    chunks: list[bytes] = []
    remaining = MAX_BODY_BYTES + 1
    while remaining > 0:
        chunk = read(remaining)
        if not isinstance(chunk, (bytes, bytearray)) or len(chunk) > remaining:
            raise SeriesError("Frankfurter returned data that is not valid JSON.")
        if len(chunk) == 0:
            break
        chunks.append(bytes(chunk))
        remaining -= len(chunk)
    body = b"".join(chunks)
    if len(body) > MAX_BODY_BYTES:
        raise SeriesError("Frankfurter returned a response that is too large.")
    return body


def _decode_payload(body: bytes) -> dict[str, object]:
    if not isinstance(body, (bytes, bytearray)):
        raise SeriesError("Frankfurter returned data that is not valid JSON.")
    try:
        payload = json.loads(body)
    except (json.JSONDecodeError, UnicodeDecodeError):
        raise SeriesError("Frankfurter returned data that is not valid JSON.") from None
    if not isinstance(payload, dict):
        raise SeriesError("Frankfurter returned data in an unexpected shape.")
    return payload


def _require_unit_amount(payload: dict[str, object]) -> None:
    amount = payload.get("amount", 1)
    if (
        isinstance(amount, bool)
        or not isinstance(amount, (int, float))
        or not math.isfinite(amount)
        or amount != 1
    ):
        raise SeriesError("Frankfurter returned rates for an unexpected amount.")


def _observation(key: object, day_rates: object, quote: str) -> Observation:
    if not isinstance(key, str) or _DATE.fullmatch(key) is None:
        raise SeriesError("Frankfurter returned a rate with an unusable date.")
    try:
        day = date.fromisoformat(key)
    except ValueError:
        raise SeriesError(
            "Frankfurter returned a rate with an unusable date."
        ) from None
    if not isinstance(day_rates, dict) or quote not in day_rates:
        raise SeriesError(f"Frankfurter did not return {quote}.")
    rate = day_rates[quote]
    if not _positive_rate(rate):
        raise SeriesError("Frankfurter returned a rate that is not a positive number.")
    return Observation(day, float(rate))


def _positive_rate(rate: object) -> bool:
    return (
        not isinstance(rate, bool)
        and isinstance(rate, (int, float))
        and math.isfinite(rate)
        and rate > 0
    )


if __name__ == "__main__":
    raise SystemExit(main())
