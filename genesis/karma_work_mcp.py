"""Private local MCP prototype. Do not expose without authentication."""
import os
from pathlib import Path
from mcp.server.fastmcp import FastMCP
from factory_supervisor import Supervisor

mcp=FastMCP("KARMA WORK",host="127.0.0.1",port=8787,stateless_http=True,json_response=True)
supervisor=Supervisor(Path(os.environ.get("KARMA_STATE_DIR","."))/"karma_work.db")

@mcp.tool()
def next_factory_instruction() -> dict:
    """Read or initialize the next instruction for the application factory."""
    return supervisor.next_instruction("factory") or {"status":"complete"}

@mcp.tool()
def factory_mission() -> str:
    """Read the persistent factory requirements."""
    return Path(__file__).with_name("APP_FACTORY_MISSION.md").read_text(encoding="utf-8")

if __name__=="__main__":
    mcp.run(transport="streamable-http")
