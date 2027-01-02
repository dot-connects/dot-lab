// Apps anyone can download today. When Play shows an app's page to everybody, add its package here:
// every [data-app] link on the lab pages turns into a download link by itself. Until then the link stays as written.
const LIVE = ["kr.dot.tripbook", "kr.dot.wherepark", "kr.dot.standscreen"];
for (const el of document.querySelectorAll("a[data-app]")) {
  if (!LIVE.includes(el.dataset.app)) continue;
  el.href = `https://play.google.com/store/apps/details?id=${el.dataset.app}&referrer=utm_source%3Dlab%26utm_medium%3Dweb%26utm_campaign%3Dbutton`;
  el.textContent = el.dataset.get || "Play 스토어에서 받기 →";
  el.classList.remove("soon");
}
