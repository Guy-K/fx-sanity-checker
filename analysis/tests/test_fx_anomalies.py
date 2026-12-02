"""Tests for the FX anomaly script. HTTP is a saved fixture, never the network."""

from __future__ import annotations

import email.message
import http.client
import io
import json
import math
import urllib.error
import urllib.request
from datetime import date, timedelta
from pathlib import Path
from typing import Any

import pytest

import fx_anomalies
from fx_anomalies import (
    DEFAULT_THRESHOLD,
    FRANKFURTER_BASE_URL,
    MAX_BODY_BYTES,
    MAX_DAYS,
    TIMEOUT_SECONDS,
    CurrencyPair,
    DailyMove,
    Observation,
    SeriesError,
    daily_moves,
    fetch_body,
    format_report,
    lookback,
    main,
    parse_pair,
    parse_series,
    select_anomalies,
    series_url,
)

FIXTURE = Path(__file__).parent / "fixtures" / "eurgbp-2026-09-03-2026-12-02.json"
FIXTURE_BYTES = FIXTURE.read_bytes()
END = date(2026, 12, 2)
EXPECTED_URL = (
    "https://api.frankfurter.dev/v1/2026-09-03..2026-12-02?base=EUR&symbols=GBP"
)
PAIR = "EURGBP"
_build_opener = getattr(fx_anomalies, "_frankfurter_opener", None)


@pytest.fixture(autouse=True)
def no_network(monkeypatch: pytest.MonkeyPatch) -> None:
    def forbid(*args: object, **kwargs: object) -> None:
        raise AssertionError("tests must not call the network")

    monkeypatch.setattr(urllib.request, "urlopen", forbid)
    if _build_opener is not None:
        monkeypatch.setattr(fx_anomalies, "_frankfurter_opener", forbid)


class FakeResponse:
    def __init__(self, body: bytes, chunk: int | None = None) -> None:
        self._body = body
        self._chunk = chunk

    def read(self, size: int = -1) -> bytes:
        if size < 0 or size > len(self._body):
            size = len(self._body)
        if self._chunk is not None:
            size = min(size, self._chunk)
        data = self._body[:size]
        self._body = self._body[size:]
        return data

    def __enter__(self) -> FakeResponse:
        return self

    def __exit__(self, *args: object) -> bool:
        return False


def recording_opener(body: bytes) -> tuple[dict[str, Any], Any]:
    seen: dict[str, Any] = {}

    def opener(request: urllib.request.Request, timeout: float) -> FakeResponse:
        seen["url"] = request.full_url
        seen["timeout"] = timeout
        seen["method"] = request.get_method()
        seen["accept"] = request.get_header("Accept")
        return FakeResponse(body)

    return seen, opener


def eur_book(rates: dict[str, float], **extra: object) -> bytes:
    payload: dict[str, object] = {
        "amount": 1.0,
        "base": "EUR",
        "rates": {day: {"GBP": rate} for day, rate in rates.items()},
    }
    payload.update(extra)
    return json.dumps(payload).encode()


def jump_series(returns: int) -> list[Observation]:
    """`returns` log returns: all zero except a final doubling."""
    start = date(2026, 1, 1)
    observations = [
        Observation(start + timedelta(days=offset), 1.0) for offset in range(returns)
    ]
    observations.append(Observation(start + timedelta(days=returns), 2.0))
    return observations


def test_parse_pair_accepts_compact_and_slash_forms() -> None:
    assert parse_pair("EURGBP") == CurrencyPair("EUR", "GBP")
    assert parse_pair("eur/gbp") == CurrencyPair("EUR", "GBP")
    assert parse_pair("GbpJpy") == CurrencyPair("GBP", "JPY")


@pytest.mark.parametrize(
    ("text", "message"),
    [
        ("", "required"),
        ("   ", "required"),
        ("EUR", "EURGBP"),
        ("EURGBP ", "EURGBP"),
        ("EUR-GBP", "EURGBP"),
        ("EU/RGBP", "EURGBP"),
        ("EUREUR", "differ"),
        ("eur/eur", "differ"),
        ("EURQQQ", "QQQ"),
        ("AEDUSD", "AED"),
    ],
)
def test_parse_pair_rejects_bad_input(text: str, message: str) -> None:
    with pytest.raises(SeriesError, match=message):
        parse_pair(text)


def test_lookback_is_a_calendar_window_ending_today() -> None:
    assert lookback(END, 90) == (date(2026, 9, 3), END)


@pytest.mark.parametrize("days", [0, -5, 100_000])
def test_lookback_rejects_a_window_outside_the_cap(days: int) -> None:
    with pytest.raises(SeriesError, match=f"1 to {MAX_DAYS}"):
        lookback(END, days)


def test_series_url_keeps_the_host_fixed() -> None:
    assert FRANKFURTER_BASE_URL == "https://api.frankfurter.dev/v1"
    assert (
        series_url(parse_pair("EURGBP"), start=date(2026, 9, 3), end=END)
        == EXPECTED_URL
    )
    usdjpy = series_url(parse_pair("USDJPY"), start=date(2026, 9, 3), end=END)
    assert usdjpy == (
        "https://api.frankfurter.dev/v1/2026-09-03..2026-12-02?base=USD&symbols=JPY"
    )
    assert usdjpy.startswith("https://api.frankfurter.dev/")


def test_saved_fixture_is_the_eurgbp_series() -> None:
    assert len(FIXTURE_BYTES) == 1948
    assert not FIXTURE_BYTES.endswith(b"\n")
    observations = parse_series(FIXTURE_BYTES, parse_pair(PAIR))
    assert len(observations) == 65
    assert observations[0] == Observation(date(2026, 9, 3), 0.86055)
    assert observations[1] == Observation(date(2026, 9, 4), 0.85898)
    assert observations[2] == Observation(date(2026, 9, 7), 0.85894)
    assert date(2026, 9, 5) not in {item.day for item in observations}
    assert date(2026, 9, 6) not in {item.day for item in observations}
    assert observations[-1] == Observation(END, 0.83385)


def test_saved_fixture_scores_successive_published_rates() -> None:
    observations = parse_series(FIXTURE_BYTES, parse_pair(PAIR))
    moves = {move.day: move for move in daily_moves(observations)}
    monday = moves[date(2026, 9, 7)]
    assert monday.log_return == pytest.approx(math.log(0.85894 / 0.85898))
    spike = moves[date(2026, 11, 19)]
    assert spike.log_return == pytest.approx(0.0034877275857740286)
    assert spike.z_score == pytest.approx(2.305978935053046)
    drop = moves[date(2026, 10, 2)]
    assert drop.z_score == pytest.approx(-2.0266126271291123)
    assert select_anomalies(list(moves.values()), threshold=3) == []
    flagged = select_anomalies(daily_moves(observations), threshold=2)
    assert [move.day for move in flagged] == [date(2026, 10, 2), date(2026, 11, 19)]
    assert select_anomalies(daily_moves(observations), threshold=spike.z_score) == []


def test_shuffled_fixture_dates_come_back_in_order() -> None:
    payload = json.loads(FIXTURE_BYTES)
    payload["rates"] = {
        key: payload["rates"][key] for key in reversed(payload["rates"])
    }
    shuffled = json.dumps(payload).encode()
    assert parse_series(shuffled, parse_pair(PAIR)) == parse_series(
        FIXTURE_BYTES, parse_pair(PAIR)
    )


@pytest.mark.parametrize(
    ("body", "message"),
    [
        (b"not-json", "not valid JSON"),
        (b"\xff", "not valid JSON"),
        (b"[]", "unexpected shape"),
        (b"", "not valid JSON"),
        (eur_book({"2026-09-03": 0.86}, base="USD"), "different base"),
        (eur_book({"2026-09-03": 0.86}, amount=100), "unexpected amount"),
        (eur_book({"2026-09-03": 0.86}, amount=True), "unexpected amount"),
        (eur_book({}), "no rates"),
        (eur_book({"20260903": 0.86}), "unusable date"),
        (eur_book({"2026-09-03": 0.0}), "positive number"),
        (eur_book({"2026-09-03": -0.5}), "positive number"),
        (
            json.dumps(
                {"amount": 1, "base": "EUR", "rates": {"2026-09-03": {"USD": 1.1}}}
            ).encode(),
            "did not return GBP",
        ),
    ],
)
def test_parse_series_rejects_a_bad_book(body: bytes, message: str) -> None:
    with pytest.raises(SeriesError, match=message):
        parse_series(body, parse_pair(PAIR))


def test_parse_series_accepts_a_book_without_an_amount() -> None:
    body = json.dumps(
        {"base": "EUR", "rates": {"2026-12-02": {"GBP": 0.83385}}}
    ).encode()
    assert parse_series(body, parse_pair(PAIR)) == [Observation(END, 0.83385)]


def test_z_score_uses_the_sample_standard_deviation() -> None:
    # Four log returns: 0, 0, 0, ln(2). The sample z of the jump is 1.5.
    # The population z would be sqrt(3), about 1.732.
    observations = [Observation(date(2026, 1, day), 1.0) for day in range(1, 5)]
    observations.append(Observation(date(2026, 1, 5), 2.0))
    moves = daily_moves(observations)
    assert moves[-1].log_return == pytest.approx(math.log(2))
    assert moves[-1].z_score == pytest.approx(1.5)
    assert select_anomalies(moves, threshold=1.5) == []
    assert select_anomalies(moves, threshold=1.5 - 1e-12) == [moves[-1]]


def test_negative_spike_uses_the_absolute_z_score() -> None:
    observations = [Observation(date(2026, 1, day), 1.0) for day in range(1, 5)]
    observations.append(Observation(date(2026, 1, 5), 0.5))
    moves = daily_moves(observations)
    assert moves[-1].z_score == pytest.approx(-1.5)
    assert select_anomalies(moves, threshold=1.5) == []
    assert select_anomalies(moves, threshold=1.5 - 1e-12) == [moves[-1]]


def test_default_threshold_flags_just_outside_three() -> None:
    moves = daily_moves(jump_series(11))
    assert moves[-1].z_score == pytest.approx(10 / math.sqrt(11))
    assert moves[-1].z_score > DEFAULT_THRESHOLD
    flagged = select_anomalies(moves, threshold=DEFAULT_THRESHOLD)
    assert [move.day for move in flagged] == [moves[-1].day]


def test_default_threshold_allows_just_inside_three() -> None:
    moves = daily_moves(jump_series(10))
    assert moves[-1].z_score == pytest.approx(9 / math.sqrt(10))
    assert moves[-1].z_score < DEFAULT_THRESHOLD
    assert select_anomalies(moves, threshold=DEFAULT_THRESHOLD) == []


def test_flat_series_has_no_anomalies_even_at_zero() -> None:
    observations = [Observation(date(2026, 1, day), 1.25) for day in range(1, 6)]
    moves = daily_moves(observations)
    assert [move.z_score for move in moves] == [0.0, 0.0, 0.0, 0.0]
    assert select_anomalies(moves, threshold=0) == []


@pytest.mark.parametrize("count", [0, 1, 2])
def test_too_few_observations_are_not_scored(count: int) -> None:
    observations = [
        Observation(date(2026, 1, day), 1.0 + day) for day in range(1, count + 1)
    ]
    assert daily_moves(observations) == []


def test_daily_moves_sorts_before_scoring() -> None:
    observations = [
        Observation(date(2026, 1, 3), 1.0),
        Observation(date(2026, 1, 1), 1.0),
        Observation(date(2026, 1, 5), 2.0),
        Observation(date(2026, 1, 2), 1.0),
        Observation(date(2026, 1, 4), 1.0),
    ]
    moves = daily_moves(observations)
    assert moves[-1].day == date(2026, 1, 5)
    assert moves[-1].z_score == pytest.approx(1.5)


def test_daily_moves_rejects_a_duplicate_date_or_a_bad_rate() -> None:
    duplicate = [
        Observation(date(2026, 1, 1), 1.0),
        Observation(date(2026, 1, 1), 1.1),
        Observation(date(2026, 1, 2), 1.2),
    ]
    with pytest.raises(SeriesError, match="more than one rate"):
        daily_moves(duplicate)
    non_positive = [
        Observation(date(2026, 1, 1), 1.0),
        Observation(date(2026, 1, 2), 0.0),
        Observation(date(2026, 1, 3), 1.1),
    ]
    with pytest.raises(SeriesError, match="positive number"):
        daily_moves(non_positive)


@pytest.mark.parametrize("threshold", [-0.1, float("nan"), float("inf")])
def test_select_anomalies_rejects_a_bad_threshold(threshold: float) -> None:
    with pytest.raises(SeriesError, match="threshold"):
        select_anomalies([], threshold=threshold)


def test_format_report_lists_each_flagged_day() -> None:
    pair = parse_pair(PAIR)
    flagged = [
        DailyMove(date(2026, 10, 2), -0.003990, -2.026613),
        DailyMove(date(2026, 11, 19), 0.003488, 2.305979),
    ]
    assert format_report(pair, flagged, threshold=2.3, observation_count=65) == (
        "EURGBP threshold=2.3\n"
        "2026-10-02 log_return=-0.003990 z=-2.026613\n"
        "2026-11-19 log_return=0.003488 z=2.305979"
    )


def test_format_report_when_nothing_is_unusual() -> None:
    text = format_report(parse_pair(PAIR), [], threshold=3, observation_count=65)
    assert text == "EURGBP threshold=3\nno unusual moves"


def test_format_report_when_the_window_is_too_short() -> None:
    text = format_report(parse_pair(PAIR), [], threshold=3, observation_count=2)
    assert text == "EURGBP threshold=3\nnot enough rates to score moves"


def test_fetch_reads_a_chunked_body_with_a_timeout() -> None:
    seen, opener = recording_opener(FIXTURE_BYTES)
    opener_chunked = _chunked(opener, FIXTURE_BYTES)
    assert fetch_body(EXPECTED_URL, opener=opener_chunked) == FIXTURE_BYTES
    assert seen["url"] == EXPECTED_URL
    assert seen["timeout"] == TIMEOUT_SECONDS
    assert seen["method"] == "GET"
    assert seen["accept"] == "application/json"


def _chunked(opener: Any, body: bytes) -> Any:
    def open_url(request: urllib.request.Request, timeout: float) -> FakeResponse:
        opener(request, timeout)
        return FakeResponse(body, chunk=5)

    return open_url


def test_fetch_rejects_an_oversized_body() -> None:
    def opener(request: urllib.request.Request, timeout: float) -> FakeResponse:
        return FakeResponse(b"x" * (MAX_BODY_BYTES + 1), chunk=4096)

    with pytest.raises(SeriesError, match="too large"):
        fetch_body(EXPECTED_URL, opener=opener)


def test_fetch_accepts_a_body_at_the_cap() -> None:
    body = b"x" * MAX_BODY_BYTES

    def opener(request: urllib.request.Request, timeout: float) -> FakeResponse:
        return FakeResponse(body, chunk=4096)

    assert fetch_body(EXPECTED_URL, opener=opener) == body


@pytest.mark.parametrize(
    "url",
    [
        "https://example.com/v1/latest",
        "http://api.frankfurter.dev/v1/2026-09-03..2026-12-02?base=EUR&symbols=GBP",
        "https://api.frankfurter.dev.evil/v1/latest",
        "https://user:pass@api.frankfurter.dev/v1/latest",
    ],
)
def test_fetch_refuses_a_url_that_is_not_frankfurter(url: str) -> None:
    def opener(request: urllib.request.Request, timeout: float) -> FakeResponse:
        raise AssertionError("opener should not be called")

    with pytest.raises(SeriesError, match="not the Frankfurter API"):
        fetch_body(url, opener=opener)


def test_fetch_http_error_omits_the_upstream_body() -> None:
    def opener(request: urllib.request.Request, timeout: float) -> FakeResponse:
        raise urllib.error.HTTPError(
            request.full_url,
            502,
            "Bad Gateway",
            None,
            io.BytesIO(b"upstream secret payload"),
        )

    with pytest.raises(SeriesError, match="HTTP 502") as caught:
        fetch_body(EXPECTED_URL, opener=opener)
    message = str(caught.value)
    assert "upstream secret" not in message
    assert "Bad Gateway" not in message


def test_fetch_timeout_has_a_clear_message() -> None:
    def opener(request: urllib.request.Request, timeout: float) -> FakeResponse:
        raise TimeoutError("timed out talking to upstream")

    with pytest.raises(SeriesError, match="did not respond in time") as caught:
        fetch_body(EXPECTED_URL, opener=opener)
    assert "upstream" not in str(caught.value)


def test_fetch_wrapped_timeout_has_the_same_message() -> None:
    def opener(request: urllib.request.Request, timeout: float) -> FakeResponse:
        raise urllib.error.URLError(TimeoutError("timed out"))

    with pytest.raises(SeriesError, match="did not respond in time"):
        fetch_body(EXPECTED_URL, opener=opener)


def _response_that_raises(error: Exception) -> Any:
    class Broken(FakeResponse):
        def read(self, size: int = -1) -> bytes:
            raise error

    def opener(request: urllib.request.Request, timeout: float) -> Broken:
        return Broken(b"")

    return opener


def test_fetch_turns_a_reset_during_read_into_a_series_error() -> None:
    opener = _response_that_raises(ConnectionResetError("reset secret"))
    with pytest.raises(SeriesError, match="could not be read") as caught:
        fetch_body(EXPECTED_URL, opener=opener)
    assert "secret" not in str(caught.value)


def test_fetch_turns_a_truncated_body_into_a_series_error() -> None:
    opener = _response_that_raises(http.client.IncompleteRead(b"secret-bytes"))
    with pytest.raises(SeriesError, match="could not be read") as caught:
        fetch_body(EXPECTED_URL, opener=opener)
    assert "secret-bytes" not in str(caught.value)


def test_fetch_read_timeout_keeps_the_timeout_message() -> None:
    opener = _response_that_raises(TimeoutError("timed out mid-body"))
    with pytest.raises(SeriesError, match="did not respond in time") as caught:
        fetch_body(EXPECTED_URL, opener=opener)
    assert "mid-body" not in str(caught.value)


def test_fetch_unreachable_omits_the_socket_error() -> None:
    def opener(request: urllib.request.Request, timeout: float) -> FakeResponse:
        raise urllib.error.URLError(OSError("Name or service not known"))

    with pytest.raises(SeriesError, match="could not be reached") as caught:
        fetch_body(EXPECTED_URL, opener=opener)
    assert "not known" not in str(caught.value)


def test_main_prints_no_unusual_moves_for_the_saved_window() -> None:
    stdout = io.StringIO()
    seen, opener = recording_opener(FIXTURE_BYTES)
    code = main(
        ["--pair", "eur/gbp", "--days", "90"],
        opener=opener,
        today=END,
        stdout=stdout,
    )
    assert code == 0
    assert seen["url"] == EXPECTED_URL
    assert seen["timeout"] == TIMEOUT_SECONDS
    assert stdout.getvalue() == "EURGBP threshold=3\nno unusual moves\n"


def test_main_prints_days_above_a_lower_threshold() -> None:
    stdout = io.StringIO()
    code = main(
        ["--pair", "EURGBP", "--days", "90", "--threshold", "2"],
        opener=recording_opener(FIXTURE_BYTES)[1],
        today=END,
        stdout=stdout,
    )
    assert code == 0
    assert stdout.getvalue() == (
        "EURGBP threshold=2\n"
        "2026-10-02 log_return=-0.003990 z=-2.026613\n"
        "2026-11-19 log_return=0.003488 z=2.305979\n"
    )


def test_main_says_when_there_are_not_enough_rates() -> None:
    stdout = io.StringIO()
    seen, opener = recording_opener(eur_book({"2026-12-02": 0.83385}))
    code = main(
        ["--pair", "EURGBP", "--days", "1"],
        opener=opener,
        today=END,
        stdout=stdout,
    )
    assert code == 0
    assert seen["url"] == (
        "https://api.frankfurter.dev/v1/2026-12-01..2026-12-02?base=EUR&symbols=GBP"
    )
    assert stdout.getvalue() == "EURGBP threshold=3\nnot enough rates to score moves\n"


def test_main_rejects_a_bad_pair_without_fetching() -> None:
    def opener(request: urllib.request.Request, timeout: float) -> FakeResponse:
        raise AssertionError("opener should not be called")

    stderr = io.StringIO()
    code = main(["--pair", "EUREUR", "--days", "90"], opener=opener, stderr=stderr)
    assert code == 1
    assert stderr.getvalue() == "Currencies in a pair must differ\n"


def _refuse_redirect(code: int, location: str) -> None:
    assert _build_opener is not None
    opener = _build_opener()
    handlers = [
        handler
        for handler in opener.handlers
        if isinstance(handler, urllib.request.HTTPRedirectHandler)
    ]
    assert len(handlers) == 1
    handler = handlers[0]
    followed = False

    class Parent:
        def open(self, *args: object, **kwargs: object) -> None:
            nonlocal followed
            followed = True
            raise AssertionError("redirect was followed")

    class Body:
        def read(self, size: int = -1) -> bytes:
            raise AssertionError("redirect body was read")

        def close(self) -> None:
            raise AssertionError("redirect body was closed")

    handler.parent = Parent()
    headers = email.message.EmailMessage()
    headers["Location"] = location
    refuse = getattr(handler, f"http_error_{code}")
    with pytest.raises(SeriesError, match="redirected") as caught:
        refuse(
            urllib.request.Request(EXPECTED_URL),
            Body(),
            code,
            "Found",
            headers,
        )
    assert followed is False
    assert location not in str(caught.value)


@pytest.mark.parametrize(
    "location",
    [
        "https://example.com/collect",
        "https://api.frankfurter.dev/v2/rates",
    ],
)
def test_redirect_is_refused_before_a_second_request(location: str) -> None:
    _refuse_redirect(302, location)


@pytest.mark.parametrize("code", [301, 303, 307, 308])
def test_every_redirect_status_is_refused(code: int) -> None:
    _refuse_redirect(code, "https://example.com/collect")


def test_fetch_uses_the_client_that_refuses_redirects(
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    assert _build_opener is not None
    seen: dict[str, Any] = {}

    def build() -> Any:
        opener = _build_opener()
        seen["opener"] = opener

        def open_url(
            request: urllib.request.Request,
            data: object = None,
            timeout: float | None = None,
        ) -> FakeResponse:
            seen["url"] = request.full_url
            seen["timeout"] = timeout
            return FakeResponse(FIXTURE_BYTES)

        opener.open = open_url
        return opener

    monkeypatch.setattr(fx_anomalies, "_frankfurter_opener", build)
    assert fetch_body(EXPECTED_URL) == FIXTURE_BYTES
    assert seen["url"] == EXPECTED_URL
    assert seen["timeout"] == TIMEOUT_SECONDS
    handlers = [
        handler
        for handler in seen["opener"].handlers
        if isinstance(handler, urllib.request.HTTPRedirectHandler)
    ]
    assert len(handlers) == 1
    assert type(handlers[0]) is not urllib.request.HTTPRedirectHandler


def test_main_rejects_a_body_that_is_not_utf8() -> None:
    stdout = io.StringIO()
    stderr = io.StringIO()
    code = main(
        ["--pair", "EURGBP", "--days", "90"],
        opener=lambda request, timeout: FakeResponse(b"\xff"),
        today=END,
        stdout=stdout,
        stderr=stderr,
    )
    assert code == 1
    assert stdout.getvalue() == ""
    assert stderr.getvalue() == "Frankfurter returned data that is not valid JSON.\n"
    assert "UnicodeDecodeError" not in stderr.getvalue()


def test_main_rejects_a_read_failure_without_a_traceback() -> None:
    stdout = io.StringIO()
    stderr = io.StringIO()
    code = main(
        ["--pair", "EURGBP", "--days", "90"],
        opener=_response_that_raises(ConnectionResetError("reset secret")),
        today=END,
        stdout=stdout,
        stderr=stderr,
    )
    assert code == 1
    assert stdout.getvalue() == ""
    assert stderr.getvalue() == (
        "Frankfurter returned a response that could not be read.\n"
    )
    assert "Traceback" not in stderr.getvalue()
    assert "secret" not in stderr.getvalue()


def test_main_exits_nonzero_when_frankfurter_fails() -> None:
    def opener(request: urllib.request.Request, timeout: float) -> FakeResponse:
        raise urllib.error.HTTPError(
            request.full_url,
            502,
            "Bad Gateway",
            None,
            io.BytesIO(b"upstream secret payload"),
        )

    stdout = io.StringIO()
    stderr = io.StringIO()
    code = main(
        ["--pair", "EURGBP", "--days", "90"],
        opener=opener,
        today=END,
        stdout=stdout,
        stderr=stderr,
    )
    assert code == 1
    assert stdout.getvalue() == ""
    assert stderr.getvalue() == "Frankfurter returned HTTP 502.\n"
    assert "upstream secret" not in stderr.getvalue()


@pytest.mark.parametrize(
    "argv",
    [
        ["--pair", "EURGBP"],
        ["--days", "90"],
        ["--pair", "EURGBP", "--days", "0"],
        ["--pair", "EURGBP", "--days", "1.5"],
        ["--pair", "EURGBP", "--days", "90", "--threshold", "-1"],
        ["--pair", "EURGBP", "--days", "90", "--threshold", "nan"],
    ],
)
def test_cli_rejects_bad_arguments(argv: list[str]) -> None:
    with pytest.raises(SystemExit) as caught:
        main(argv)
    assert caught.value.code == 2
