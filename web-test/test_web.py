"""End-to-end test of the KL Cooking web version in a real (headless) Chrome.
Google Drive is faked with request interception; nothing leaves the machine."""
import io, json, subprocess, sys, time, threading, http.server, socketserver, os, functools
from playwright.sync_api import sync_playwright
from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "web")
SHOTS = "/tmp/webshots"; os.makedirs(SHOTS, exist_ok=True)
PORT = 8765
RID = "1RecipeIdRecipeIdRecipeId_001"
RID_XSS = "1XssXssXssXssXssXssXss_0002"
RID_MISSING = "1MissingMissingMissing__0003"

def png(color):
    b = io.BytesIO(); Image.new("RGB", (800, 500), color).save(b, "JPEG"); return b.getvalue()

RECIPES = {
  RID: {"v":1,"id":"abc","title":"Grandma's Chili","description":"Smoky and slow.","servings":"6","prepMin":15,"cookMin":90,
        "tags":["dinner","spicy"],"cover":{"u":"c","d":"photoCover","n":"Fresh out of the pot"},
        "ingredients":[{"amount":"2 lb","name":"ground beef"},{"amount":"1 can","name":"kidney beans"}],
        "steps":[{"text":"Brown the beef in a large pot.","timerSec":3,"photo":{"u":"s","d":"photoStep","n":"Brown, not grey"}},
                 {"text":"Add beans and simmer.","timerSec":0,"photo":None},
                 {"text":"Serve hot.","timerSec":0,"photo":None}]},
  RID_XSS: {"v":1,"id":"x","title":"<img src=x onerror=window.__pwned=1>Evil","description":"<script>window.__pwned=1</script>",
            "ingredients":[{"amount":"<b>1</b>","name":"<i>x</i>"}],"steps":[{"text":"<img src=x onerror=window.__pwned=1>","timerSec":0}]},
}
PHOTOS = {"photoCover": png((217,83,30)), "photoStep": png((79,122,58))}

class Quiet(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a): pass

def serve():
    h = functools.partial(Quiet, directory=ROOT)
    socketserver.TCPServer.allow_reuse_address = True
    s = socketserver.TCPServer(("127.0.0.1", PORT), h)
    threading.Thread(target=s.serve_forever, daemon=True).start(); return s

fails = []
def check(name, cond, extra=""):
    print(("PASS " if cond else "FAIL ") + name + (("  -> " + str(extra)) if (extra and not cond) else ""))
    if not cond: fails.append(name)

drive_calls = []
def drive(route):
    url = route.request.url
    drive_calls.append(url)
    fid = url.split("/files/")[1].split("?")[0]
    if "key=testkey" not in url: return route.fulfill(status=403, body="{}")
    if fid in RECIPES: return route.fulfill(status=200, content_type="application/json", body=json.dumps(RECIPES[fid]))
    if fid in PHOTOS: return route.fulfill(status=200, content_type="image/jpeg", body=PHOTOS[fid])
    return route.fulfill(status=404, body="{}")

srv = serve()
with sync_playwright() as p:
    b = p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
    ctx = b.new_context(viewport={"width": 390, "height": 800}, device_scale_factor=2, accept_downloads=False)
    ctx.add_init_script("window.confirm = () => true;")
    ctx.route("**/config.js*", lambda r: r.fulfill(content_type="application/javascript", body='window.KL_CONFIG={API_KEY:"testkey",APP_LINK:"https://play.google.com/x"};'))
    ctx.route("https://www.googleapis.com/drive/v3/files/**", drive)
    page = ctx.new_page()
    errors = []
    page.on("pageerror", lambda e: errors.append(str(e)))
    page.on("console", lambda m: errors.append(m.text) if m.type == "error" and "404" not in m.text and "403" not in m.text else None)
    base = f"http://127.0.0.1:{PORT}/index.html"

    # ---- landing
    page.goto(base)
    check("landing shows heading", "Cook along" in page.inner_text("h1"))
    check("landing shows app link", page.locator("a[href='https://play.google.com/x']").count() == 1)
    page.fill("#link", "not a link"); page.click("#open")
    check("bad link rejected on landing", "doesn't look like" in page.inner_text("#linkerr"))
    page.screenshot(path=f"{SHOTS}/1_landing.png")
    page.fill("#link", f"https://example.web.app/#r={RID}"); page.click("#open")
    page.wait_for_selector("#title")

    # ---- recipe view
    check("title", page.inner_text("#title") == "Grandma's Chili")
    check("document title", "Grandma's Chili" in page.title())
    chips = page.inner_text(".chips")
    check("chips show servings/prep/cook/total/tags", all(x in chips for x in ["Serves 6", "Prep 15 min", "Cook 1 hr 30 min", "Total 1 hr 45 min", "#spicy"]), chips)
    ing = page.inner_text("#ingredients")
    check("ingredients listed", "2 lb" in ing and "kidney beans" in ing, ing)
    body = page.inner_text("main")
    check("cover photo note shown", "Fresh out of the pot" in body)
    check("step photo note shown", "Brown, not grey" in body)
    check("timer label shown", "Timer: 3 sec" in body)
    page.wait_for_function("Array.from(document.images).every(i => i.complete && i.naturalWidth > 0)")
    check("both photos loaded from Drive with key", sum("alt=media" in u and "photo" in u for u in drive_calls) >= 2)
    check("app deep link", page.locator("a[href^='klcooking://r/']").count() == 1)
    page.screenshot(path=f"{SHOTS}/2_recipe.png", full_page=True)

    # ---- cook mode
    page.click("#start")
    page.wait_for_selector("#steptext")
    check("cook step 1 text", "Brown the beef" in page.inner_text("#steptext"))
    check("cook step counter", "Step 1 of 3" in page.inner_text("#stepof"))
    check("cook photo note visible", "Brown, not grey" in page.inner_text("#cook"))
    check("back disabled on first step", page.locator("#back").is_disabled())
    check("timer starts at 00:03", page.inner_text("#tbig") == "00:03")
    page.screenshot(path=f"{SHOTS}/3_cook.png")
    page.click("#tstart")
    page.wait_for_selector("#tpause")
    page.click("#tpause"); page.wait_for_selector("#tresume")
    paused = page.inner_text("#tbig"); time.sleep(1.2)
    check("paused timer does not move", page.inner_text("#tbig") == paused, paused)
    page.click("#tresume"); page.wait_for_selector("#tpause")
    page.wait_for_selector("#tdismiss", timeout=6000)
    check("timer finishes -> Time's up", "Time's up" in page.inner_text(".timer-card"))
    check("timer strip shows Done!", "Done!" in page.inner_text(".strips"))
    page.screenshot(path=f"{SHOTS}/4_timer_done.png")
    page.click("#tdismiss")
    check("dismiss clears strip", page.locator(".strips").count() == 0)
    page.click("#treset") if page.locator("#treset").count() else None
    check("timer card back to start", page.inner_text("#tbig") == "00:03")

    # timer keeps running while moving to another step; strip click returns
    page.click("#tstart"); page.click("#next")
    check("moved to step 2", "Add beans" in page.inner_text("#steptext"))
    check("running timer still shown on step 2", page.locator(".strips .strip").count() == 1)
    page.click(".strips .strip .l")
    check("clicking strip returns to its step", "Brown the beef" in page.inner_text("#steptext"))
    page.wait_for_selector("#tdismiss", timeout=6000); page.click("#tdismiss")

    # ingredients sheet
    page.click("#ingbtn"); page.wait_for_selector(".sheet")
    page.locator(".sheet input[type=checkbox]").first.check()
    check("ingredient tick strikes through", page.locator(".sheet label.on").count() == 1)
    page.screenshot(path=f"{SHOTS}/5_ingredients.png")
    page.click(".sheet-bg", position={"x": 5, "y": 5})
    check("sheet closes on backdrop click", page.locator(".sheet").count() == 0)
    page.click("#ingbtn"); check("tick remembered", page.locator(".sheet label.on").count() == 1)
    page.click(".sheet .btn.text >> text=Close")

    # quick timer
    page.click("#quick"); page.fill("#qmin", "1"); page.fill("#qsec", "30"); page.click("#qgo")
    check("quick timer appears", "1 min 30 sec" in page.inner_text(".strips"))
    page.click(".strips .icon")  # dismiss it
    check("quick timer dismissed", page.locator(".strips").count() == 0)

    # navigate to the end
    page.click("#next"); page.click("#next") if "Serve hot" not in page.inner_text("#steptext") else None
    check("last step", "Serve hot" in page.inner_text("#steptext"))
    check("last button says Finish", "Finish" in page.inner_text("#next"))
    page.click("#next"); page.wait_for_selector("#enjoy")
    check("done screen", "Enjoy your Grandma's Chili" in page.inner_text("#enjoy"))
    page.screenshot(path=f"{SHOTS}/6_done.png")
    page.click("text=Cook it again"); check("cook again restarts", "Step 1 of 3" in page.inner_text("#stepof"))
    page.click("#cookclose")
    check("close leaves cook mode", page.locator("#cook").is_hidden())

    # ---- security: recipe text must never run as HTML
    page.goto(base + f"#r={RID_XSS}"); page.wait_for_selector("#title")
    check("html in title shown as text", "<img" in page.inner_text("#title"))
    check("no script ran", page.evaluate("window.__pwned") is None)
    check("no injected elements", page.locator("main img[src='x']").count() == 0 and page.locator("main b").count() == 0)
    page.click("#start"); page.wait_for_selector("#steptext")
    check("html in step shown as text in cook mode", "<img" in page.inner_text("#steptext") and page.evaluate("window.__pwned") is None)
    page.click("#cookclose")

    # ---- errors
    page.goto(base + f"#r={RID_MISSING}"); page.wait_for_selector("#error")
    check("missing/unshared recipe message", "isn't available" in page.inner_text("#error"))
    page.screenshot(path=f"{SHOTS}/7_error.png")

    # ---- unconfigured site
    ctx2 = b.new_context(viewport={"width": 390, "height": 800})
    ctx2.route("**/config.js*", lambda r: r.fulfill(content_type="application/javascript", body='window.KL_CONFIG={API_KEY:"PASTE_YOUR_API_KEY_HERE"};'))
    p2 = ctx2.new_page(); p2.goto(base + f"#r={RID}"); p2.wait_for_selector("#error")
    check("unconfigured site explains what to do", "config.js" in p2.inner_text("#error"))

    # ---- desktop layout + print css sanity
    page.set_viewport_size({"width": 1200, "height": 900}); page.goto(base + f"#r={RID}"); page.wait_for_selector("#title")
    w = page.evaluate("document.querySelector('main').getBoundingClientRect().width")
    check("desktop content stays readable width", w <= 760, w)
    page.screenshot(path=f"{SHOTS}/8_desktop.png")

    check("no JavaScript errors", not errors, errors)
    b.close()
srv.shutdown()
print("\nFAILED: %d" % len(fails) if fails else "\nALL WEB TESTS PASSED")
sys.exit(1 if fails else 0)
