// À deux : widget iPhone (Scriptable)
// Lance ce script une fois dans Scriptable pour entrer votre code.
const SITE = "https://seven12pp.github.io/a-deux/";
const KEY = "a-deux-code";
const fm = FileManager.local();
const cache = fm.joinPath(fm.documentsDirectory(), "a-deux.png");

async function askCode() {
  const a = new Alert();
  a.title = "Votre code";
  a.message = "Le code à 10 caractères créé sur le Samsung.";
  a.addTextField("XXXXX-XXXXX", "");
  a.addAction("Valider");
  a.addCancelAction("Annuler");
  if ((await a.presentAlert()) < 0) return;
  const c = a.textFieldValue(0).toUpperCase().replace(/[^A-Z0-9]/g, "");
  if (c.length !== 10) {
    const e = new Alert();
    e.title = "Code incorrect";
    e.message = "Il doit contenir 10 caractères.";
    e.addAction("OK");
    await e.presentAlert();
    return askCode();
  }
  if (fm.fileExists(cache)) fm.remove(cache);
  Keychain.set(KEY, c);
}

// Renvoie "ok", "vide" ou "hors ligne". Le dernier dessin reste en réserve.
async function update(code) {
  try {
    const w = new WebView();
    await w.loadURL(SITE + "?widget=1#" + code);
    const r = JSON.parse(await w.evaluateJavaScript(
      "window.widgetImage(720).then(completion, () => completion('{\"ok\":false}')); null", true));
    if (!r.ok) return "hors ligne";
    if (!r.n) { if (fm.fileExists(cache)) fm.remove(cache); return "vide"; }
    fm.write(cache, Data.fromBase64String(r.png));
    return "ok";
  } catch (e) {
    console.log(String(e));
    return "hors ligne";
  }
}

function build(state, code) {
  const w = new ListWidget();
  const g = new LinearGradient();
  g.colors = [new Color("#3d5f9e"), new Color("#1a2140"), new Color("#1c5560")];
  g.locations = [0, 0.5, 1];
  g.startPoint = new Point(0, 0);
  g.endPoint = new Point(1, 1);
  w.backgroundGradient = g;
  w.setPadding(6, 6, 6, 6);
  w.refreshAfterDate = new Date(Date.now() + 5 * 60 * 1000);
  w.url = SITE + (code ? "#" + code : "");
  if (code && fm.fileExists(cache)) {
    const i = w.addImage(fm.readImage(cache));
    i.centerAlignImage();
    i.applyFittingContentMode();
  } else {
    const t = w.addText(!code ? "Ouvre Scriptable pour entrer votre code" : state === "vide" ? "Touche pour dessiner" : "Serveur injoignable");
    t.font = Font.mediumSystemFont(15);
    t.textColor = Color.white();
    t.centerAlignText();
  }
  return w;
}

async function main() {
  if (config.runsInApp) {
    let ask = !Keychain.contains(KEY);
    if (!ask) {
      const m = new Alert();
      m.title = "À deux";
      m.addAction("Voir l'aperçu");
      m.addAction("Changer le code");
      m.addCancelAction("Fermer");
      const n = await m.presentSheet();
      if (n < 0) return;
      ask = n === 1;
    }
    if (ask) await askCode();
  }
  const code = Keychain.contains(KEY) ? Keychain.get(KEY) : "";
  const state = code ? await update(code) : "";
  const widget = build(state, code);
  if (config.runsInWidget) Script.setWidget(widget);
  else if (code) {
    if (state === "hors ligne") {
      const e = new Alert();
      e.title = "Serveur injoignable";
      e.message = "Vérifie la connexion, puis relance le script.";
      e.addAction("OK");
      await e.presentAlert();
    }
    await widget.presentLarge();
  }
}

await main();
Script.complete();
