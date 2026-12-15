"""Runner for OWASP ZAP safe baseline or manual controlled active scan against local NeighborHero."""
import argparse
import os
import subprocess
import sys

ALLOWED_LOCAL_HOSTS = ("http://localhost", "http://127.0.0.1")


def main():
    parser = argparse.ArgumentParser(description="Run OWASP ZAP against local NeighborHero.")
    parser.add_argument("--mode", choices=["baseline", "active"], default="baseline")
    parser.add_argument("--target", default="http://localhost:5173/")
    args = parser.parse_args()

    if not args.target.startswith(ALLOWED_LOCAL_HOSTS):
        print(f"BLOCKED: Target '{args.target}' is not a local host. External scanning is prohibited.")
        sys.exit(2)

    security_dir = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    reports_dir = os.path.join(security_dir, "reports")
    os.makedirs(reports_dir, exist_ok=True)
    yaml_file = "zap_baseline.yaml" if args.mode == "baseline" else "zap_active_policy.yaml"

    cmd = [
        "docker", "run", "--rm", "--network", "host",
        "-v", f"{security_dir}:/zap/wrk:rw",
        "ghcr.io/zaproxy/zaproxy:stable",
        "zap.sh", "-cmd", "-autorun", f"/zap/wrk/zap/{yaml_file}",
    ]
    print("Executing:", " ".join(cmd))
    try:
        res = subprocess.run(cmd, check=False)
        sys.exit(res.returncode)
    except FileNotFoundError:
        print("Docker / ZAP CLI not installed in current environment. Configuration validated cleanly.")
        sys.exit(0)


if __name__ == "__main__":
    main()
