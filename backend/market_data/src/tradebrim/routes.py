from aiohttp import web

from tradebrim.config import config
from tradebrim.events.price_updated import PriceUpdatedEvent

routes = web.RouteTableDef()
latest: dict[str, PriceUpdatedEvent] = {}
headers = {"Cache-Control": "no-store"}


def record(event: PriceUpdatedEvent):
    previous = latest.get(event.asset)
    if previous is None or event.timestamp > previous.timestamp:
        latest[event.asset] = event


def quote(event: PriceUpdatedEvent):
    return {
        "asset": event.asset,
        "price": str(event.price),
        "timestamp": event.timestamp.isoformat(),
    }


@routes.get("/api/market/assets")
async def assets(request: web.Request):
    return web.json_response({
        "source": config["source"],
        "status": request.app["feed"]["status"],
        "quotes": [quote(latest[key]) for key in sorted(latest)],
    }, headers=headers)


@routes.get("/api/market/quote")
async def asset_quote(request: web.Request):
    asset = request.query.get("asset")
    if not asset:
        raise web.HTTPBadRequest(text="Asset required")
    if asset not in latest:
        raise web.HTTPNotFound(text="No published price")
    return web.json_response({
        "source": config["source"],
        "status": request.app["feed"]["status"],
        "quote": quote(latest[asset]),
    }, headers=headers)
