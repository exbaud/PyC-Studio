import ctypes
import gc
import io
import json
import os
import sys
import threading
import time
import traceback
import tracemalloc


class _CallbackStream(io.TextIOBase):
    def __init__(self, emit_fn):
        super().__init__()
        self._emit_fn = emit_fn

    @property
    def encoding(self):
        return "utf-8"

    def isatty(self):
        return False

    def writable(self):
        return True

    def write(self, s):
        if s is None:
            return 0
        text = str(s)
        if text:
            self._emit_fn(text)
        return len(text)

    def writelines(self, lines):
        for line in lines:
            self.write(line)

    def flush(self):
        pass


class _InteractiveStdin(io.TextIOBase):
    def __init__(self, bridge):
        super().__init__()
        self._bridge = bridge
        self._buffer = ""
        self._eof = False

    @property
    def encoding(self):
        return "utf-8"

    def isatty(self):
        return True

    def readable(self):
        return True

    def readline(self, size=-1):
        if self._eof:
            return ""
        if not self._buffer:
            line = self._bridge.readInputLine()
            if line is None:
                if self._bridge.isCancelled():
                    raise KeyboardInterrupt("Execution stopped")
                self._eof = True
                return ""
            self._buffer = str(line)
        if size is None or size < 0 or size >= len(self._buffer):
            out = self._buffer
            self._buffer = ""
            return out
        out = self._buffer[:size]
        self._buffer = self._buffer[size:]
        return out

    def read(self, size=-1):
        if size is None or size < 0:
            chunks = []
            while True:
                line = self.readline(-1)
                if line == "":
                    break
                chunks.append(line)
            return "".join(chunks)
        result = []
        remaining = size
        while remaining > 0:
            part = self.readline(remaining)
            if part == "":
                break
            result.append(part)
            remaining -= len(part)
        return "".join(result)


def interrupt_thread(thread_id):
    try:
        tid = ctypes.c_long(int(thread_id))
        res = ctypes.pythonapi.PyThreadState_SetAsyncExc(
            tid, ctypes.py_object(KeyboardInterrupt)
        )
        if res > 1:
            ctypes.pythonapi.PyThreadState_SetAsyncExc(tid, None)
            return False
        return res == 1
    except Exception:
        return False


def _extract_user_error_line(exc, tb_list, script_name):
    if isinstance(exc, SyntaxError) and getattr(exc, "lineno", None):
        return int(exc.lineno)
    for frame in reversed(tb_list):
        if frame.filename == script_name:
            return int(frame.lineno)
    return None


def execute_script(file_name, code, working_dir, timeout_seconds, memory_limit_mb, bridge):
    script_name = file_name or "script.py"
    old_stdin = sys.stdin
    old_stdout = sys.stdout
    old_stderr = sys.stderr
    old_argv = list(sys.argv)
    old_cwd = os.getcwd()
    old_trace = sys.gettrace()

    stdout_stream = _CallbackStream(bridge.onStdout)
    stderr_stream = _CallbackStream(bridge.onStderr)
    stdin_stream = _InteractiveStdin(bridge)

    timeout_sec = max(1, int(timeout_seconds))
    memory_limit_bytes = max(0, int(memory_limit_mb)) * 1024 * 1024

    start_ns = time.perf_counter_ns()
    deadline_monotonic = time.monotonic() + float(timeout_sec)

    status = "SUCCESS"
    error_type = ""
    error_message = ""
    error_line = None
    peak_bytes = 0

    trace_counter = 0

    def _trace_guard(frame, event, arg):
        nonlocal trace_counter
        if bridge.isCancelled():
            raise KeyboardInterrupt("Execution stopped")
        if time.monotonic() >= deadline_monotonic:
            raise TimeoutError(f"Execution exceeded {timeout_sec}s timeout")
        trace_counter += 1
        if memory_limit_bytes > 0 and (trace_counter & 255) == 0:
            current_mem, _ = tracemalloc.get_traced_memory()
            if current_mem > memory_limit_bytes:
                raise MemoryError(
                    f"Memory limit exceeded ({memory_limit_mb} MB)"
                )
        return _trace_guard

    try:
        bridge.onThreadStarted(threading.get_ident())
        if working_dir and os.path.isdir(working_dir):
            os.chdir(working_dir)

        sys.stdin = stdin_stream
        sys.stdout = stdout_stream
        sys.stderr = stderr_stream
        sys.argv = [script_name]

        if memory_limit_bytes > 0:
            tracemalloc.start(1)

        compiled = compile(code, script_name, "exec")
        exec_globals = {
            "__name__": "__main__",
            "__file__": script_name,
            "__builtins__": __builtins__,
        }

        sys.settrace(_trace_guard)
        exec(compiled, exec_globals)
    except KeyboardInterrupt as exc:
        status = "STOPPED"
        error_type = "KeyboardInterrupt"
        error_message = str(exc) or "Interrupted"
    except TimeoutError as exc:
        status = "TIMEOUT"
        error_type = "TimeoutError"
        error_message = str(exc)
    except MemoryError as exc:
        status = "MEMORY_LIMIT"
        error_type = "MemoryError"
        error_message = str(exc)
    except SystemExit as exc:
        code_val = exc.code
        if code_val not in (None, 0):
            status = "ERROR"
            error_type = "SystemExit"
            error_message = str(code_val)
    except BaseException as exc:
        status = "ERROR"
        error_type = type(exc).__name__
        error_message = str(exc)
        tb = traceback.extract_tb(exc.__traceback__)
        error_line = _extract_user_error_line(exc, tb, script_name)
        formatted = traceback.format_exc()
        stderr_stream.write(formatted)
    finally:
        sys.settrace(old_trace)
        if tracemalloc.is_tracing():
            _, peak_bytes = tracemalloc.get_traced_memory()
            tracemalloc.stop()
        sys.stdin = old_stdin
        sys.stdout = old_stdout
        sys.stderr = old_stderr
        sys.argv = old_argv
        try:
            os.chdir(old_cwd)
        except Exception:
            pass
        gc.collect()

    duration_ms = max(1, int((time.perf_counter_ns() - start_ns) // 1_000_000))
    return json.dumps(
        {
            "status": status,
            "errorType": error_type,
            "errorMessage": error_message,
            "errorLine": error_line,
            "durationMs": duration_ms,
            "peakMemoryBytes": int(peak_bytes),
        }
    )
