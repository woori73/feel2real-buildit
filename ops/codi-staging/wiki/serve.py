"""Run a disposable, signed, read-only buildit-wiki for the staging pilot."""
import os
from pathlib import Path
import sys
from tempfile import TemporaryDirectory

import uvicorn
from starlette.requests import Request
from starlette.responses import Response

BACKEND = Path(__file__).resolve().parents[3] / "problem-generator/wiki-backend-src/backend"
CONTEXT = "/api/workspaces/final/context"


def create_app(state, pilot_id):
    # main initializes SQLite at import. Set *all* paths before loading the backend.
    os.environ.update(
        BUILDIT_WIKI_DB_PATH=str(state / "wiki.db"),
        BUILDIT_WIKI_WORKSPACE=str(state),
        BUILDIT_WIKI_WORKSPACE_CATALOG=str(state / "catalog.db"),
        BUILDIT_WIKI_SEED_DEFAULT_TWINS="0",
        BUILDIT_WIKI_ALLOW_UNSIGNED_IDENTITY="0",
    )
    sys.path.insert(0, str(BACKEND))
    import main as wiki
    import workspace

    pilot = workspace.WikiIdentity(pilot_id, "codi-env-pilot", "TUTOR")
    owner = workspace.resolve_workspace(pilot, wiki.DB_PATH)
    token = workspace.set_current_workspace(owner)
    try:
        wiki.init_db()
        wiki.migrate_schema()
        with wiki.get_db() as db:
            workspace.migrate_owned_tables(db, owner.workspace_id)
        wiki.create_exam_material(
            core_type="school_print", school="다온시연중학교(가명)", grade="2", year=2026,
            semester="2", exam="기말", subject="영어", title="시연용 영어 기말 범위 안내",
            html_text="<p>가명 학교 예시 자료입니다. 시험 범위는 3과 비교급과 4과 미래 표현입니다.</p>",
            student_id=None, original=None, json_file=None, json_text="",
        )
    finally:
        workspace.reset_current_workspace(token)

    @wiki.app.middleware("http")
    async def pilot_read_only(request: Request, call_next):
        if request.method == "GET" and request.url.path == "/api/health":
            return await call_next(request)
        if request.method != "GET" or request.url.path != CONTEXT:
            return Response(status_code=404)
        try:
            identity = workspace.verify_identity(request.headers)
        except ValueError:
            return Response(status_code=401)
        if identity != pilot or not request.headers.get("x-buildit-readonly-signature"):
            return Response(status_code=403)
        # The backend verifies the read-only signature and opens the owner's DB in mode=ro.
        return await call_next(request)

    return wiki.app


if __name__ == "__main__":
    pilot_id = os.environ["CODI_STAGING_PILOT_ID"]
    if not pilot_id.isascii() or not pilot_id.isdecimal() or int(pilot_id) < 1:
        sys.exit("CODI_STAGING_PILOT_ID must be the staging pilot's numeric ID")
    secret = Path(os.environ["CREDENTIALS_DIRECTORY"], "wiki-identity").read_text().strip()
    if not secret:
        sys.exit("Empty staging Wiki signing credential")
    os.environ["WIKI_IDENTITY_SECRET"] = secret
    with TemporaryDirectory(prefix="wiki-", dir=os.environ["RUNTIME_DIRECTORY"]) as directory:
        uvicorn.run(create_app(Path(directory), pilot_id), host="127.0.0.1", port=18083,
                    access_log=False)
