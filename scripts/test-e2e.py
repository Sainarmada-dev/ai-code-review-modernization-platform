"""Exercise the real packaged REST service and STDIO MCP server without a model account."""
import json
import pathlib
import queue
import socket
import subprocess
import tempfile
import threading
import time
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]
JAR = ROOT / "target/ai-code-review-modernization-platform-0.2.0.jar"


def http_test():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]
    base = f"http://127.0.0.1:{port}"
    with tempfile.TemporaryFile(mode="w+") as log:
        p = subprocess.Popen(["java", "-jar", str(JAR), f"--server.port={port}"], stdout=log, stderr=log)
        try:
            for _ in range(120):
                if p.poll() is not None:
                    raise RuntimeError("Server exited during startup")
                try:
                    with urllib.request.urlopen(base + "/api/v1/health", timeout=1) as response:
                        if json.load(response)["status"] == "UP":
                            break
                except OSError:
                    time.sleep(.5)
            else:
                raise TimeoutError("HTTP startup timed out")
            with urllib.request.urlopen(base + "/", timeout=5) as response:
                assert "Java Review Studio" in response.read().decode()
            for asset in ("/app.js", "/styles.css"):
                with urllib.request.urlopen(base + asset, timeout=5) as response:
                    assert response.status == 200 and response.read()
            body = json.dumps({"files": {"Demo.java": 'class Demo { String password = "test-demo"; }'}, "ai": False}).encode()
            req = urllib.request.Request(base + "/api/v1/review", data=body, headers={"Content-Type": "application/json"})
            with urllib.request.urlopen(req, timeout=10) as response:
                report = json.load(response)
            assert report["plan"]["gate"] == "FAIL"
            assert report["review"]["findings"][0]["rule"] == "SEC-001"
            assert report["advice"]["status"] == "disabled"
            assert "test-demo" not in json.dumps(report)
            print("Packaged dashboard assets, health, and REST review passed")
        except Exception:
            log.seek(0)
            print(log.read())
            raise
        finally:
            p.terminate()
            try:
                p.wait(10)
            except subprocess.TimeoutExpired:
                p.kill()
                p.wait()


def mcp_test():
    with tempfile.TemporaryFile(mode="w+") as errs:
        p = subprocess.Popen(
            ["java", "-jar", str(JAR), "--spring.profiles.active=mcp"],
            stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=errs, text=True, bufsize=1,
        )
        messages = queue.Queue()

        def read():
            for line in p.stdout:
                messages.put(line)
            messages.put(None)

        threading.Thread(target=read, daemon=True).start()

        def send(payload):
            p.stdin.write(json.dumps({"jsonrpc": "2.0", **payload}) + "\n")
            p.stdin.flush()

        def receive(request_id, timeout=45):
            deadline = time.monotonic() + timeout
            while time.monotonic() < deadline:
                line = messages.get(timeout=max(.1, deadline - time.monotonic()))
                if line is None:
                    raise RuntimeError("MCP server stopped")
                message = json.loads(line)
                if message.get("id") == request_id:
                    assert "error" not in message, message
                    return message["result"]
            raise TimeoutError("No MCP reply")

        try:
            send({"id": 1, "method": "initialize", "params": {
                "protocolVersion": "2024-11-05", "capabilities": {},
                "clientInfo": {"name": "ci-smoke", "version": "1.0"}}})
            initialized = receive(1)
            assert initialized["serverInfo"]["name"] == "java-review-platform"
            send({"method": "notifications/initialized"})
            send({"id": 2, "method": "tools/list", "params": {}})
            listed = receive(2)
            assert "review_java_source" in [t["name"] for t in listed["tools"]]
            send({"id": 3, "method": "tools/call", "params": {
                "name": "review_java_source",
                "arguments": {"filename": "Demo.java", "source": 'class Demo { boolean ok(String s) { return s == "yes"; } }'}}})
            result = receive(3)
            assert not result.get("isError", False), result
            assert "QUALITY-002" in json.dumps(result), result
            print("MCP initialize, tools/list and tools/call passed")
        except Exception:
            errs.seek(0)
            print(errs.read())
            raise
        finally:
            if p.poll() is None:
                p.terminate()
                try:
                    p.wait(10)
                except subprocess.TimeoutExpired:
                    p.kill()
                    p.wait()


if __name__ == "__main__":
    http_test()
    mcp_test()
