"""A gate and a one-seat book, the two shapes a sequence table drives."""
import threading
import time


class Gate:
    def __init__(self, mark=""):
        self._phase = "new"
        self._seats = 1
        self._race = mark
        self._lock = threading.Lock()

    def open(self):
        return self._move("new", "open")

    def block(self):
        return self._move("open", "blocked")

    def release(self):
        return self._move("open", "released")

    def phase(self):
        return self._phase

    def released(self):
        return self._phase == "released"

    def book(self):
        if self._race == "racy":
            return self._racy()
        return self._safe()

    def _move(self, needed, nxt):
        if self._phase != needed:
            return "refused"
        self._phase = nxt
        return "ok"

    def _safe(self):
        with self._lock:
            return self._take()

    def _racy(self):
        seen = self._seats
        if seen <= 0:
            return "full"
        time.sleep(0.05)
        self._seats = seen - 1
        return "booked"

    def _take(self):
        if self._seats <= 0:
            return "full"
        self._seats -= 1
        return "booked"
