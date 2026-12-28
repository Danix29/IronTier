// Puts first the option for this phone. Without JavaScript both are shown just the same.
const isApple = /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
const isAndroid = /Android/.test(navigator.userAgent);
const [android, iphone] = ["android", "iphone"].map((id) => document.getElementById(id));
if (isApple) iphone.parentNode.prepend(iphone);
if (isApple) android.classList.add("second");
if (isAndroid) iphone.classList.add("second");
if (new URLSearchParams(location.search).has("pronto")) document.getElementById("missing").hidden = false;
