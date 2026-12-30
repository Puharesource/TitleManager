"""Synchronize reviewed listing copy only. Never change files or visibility."""

import os
import sys
from http.client import HTTPException

from listings import ASSETS, description, markdown
from marketplace_api import HANGAR, Rejected, hangar_auth, request, require
from marketplaces import MODRINTH, PROJECTS


def sync(site, env):
    require(
        site in {"modrinth", "hangar"}, "Use the manual listing artifact for this site."
    )
    project, token = env.get("PROJECT_ID"), env.get("SITE_TOKEN")
    require(
        project == PROJECTS[site] and token, "Check the listing ID and edit permission."
    )
    body = markdown(description(), env.get("MEDIA_URL"))
    require(
        all(f"/{asset})" in body for asset in ASSETS), "Missing reviewed media URLs."
    )

    if site == "modrinth":
        host, path = MODRINTH, f"/v2/project/{project}"
        auth = {"Authorization": token}
        current = request(host, path, auth)
        require(current["id"] == project, "Unexpected Modrinth project.")
        old, patch = current["body"], {"body": body}
    else:
        host, path = HANGAR, f"/api/v1/pages/editmain/{project}"
        auth = hangar_auth(token)
        old = request(host, f"/api/v1/pages/main/{project}", auth, plain=True)
        patch = {"content": body}
    if old.strip() == body.strip():
        return f"Skipped unchanged {site} description."
    request(host, path, auth, data=patch, method="PATCH", plain=True)
    return f"Updated the {site} description."


if __name__ == "__main__":
    try:
        print(sync(sys.argv[1], os.environ))
    except Rejected as exc:
        sys.exit(str(exc))
    except (HTTPException, OSError, ValueError, LookupError, TypeError, AttributeError):
        sys.exit(
            "Listing request failed. Check the project's description before retrying."
        )
