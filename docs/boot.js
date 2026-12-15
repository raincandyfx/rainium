document.documentElement.classList.add("js");
// The intro shows whenever the site is opened or reloaded on the home page
if (!location.hash || location.hash === "#") document.documentElement.classList.add("intro-on");
