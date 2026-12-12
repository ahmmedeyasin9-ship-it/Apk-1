ARCHER AI - A to Z package
==========================

web/      -> HTML app (index.html). Shobcheye shohoj.
android/  -> Android Studio / GitHub project (full auto call, SMS, WhatsApp send)

--- HTML (web) ---
Phone-e Chrome-e index.html khulle chole. Boro kore chalate:
 1. web folder-ta kono free hosting-e upload koro (Netlify Drop / GitHub Pages / Cloudflare Pages) - HTTPS lagbe, noile mic cholbe na.
 2. Phone Chrome-e link khulo > menu > "Add to Home screen" / "Install app". Eta-i app hoye jabe.
 3. APK chaile: oi link PWABuilder.com-e diye "Android" package download koro (free).
 Settings-e API key dao (Google Gemini ba Anthropic, auto chine). Key na dileo chhoto command cholbe: news, task X, search X, call 01..., mone rakho X. START chepe kotha bolo (Chrome lagbe).
 Shimabodhota: browser-e call/WhatsApp auto-send hoy na, dialer/chat khule dey, tumi Send chapo.

--- Android (full auto) ---
 1. android/ folder-er shob file GitHub repo-te upload koro (.github shoho).
 2. Actions > Build APK > Run workflow.
 3. Artifacts theke ArcherAI-apk nambo, app-debug.apk install koro.
 4. App prothom khulle PERMISSIONS list ashbe. Protita-r FIX chapo, ota shorashori oi Settings page-e nie jabe (Mic, Contacts/Call/SMS, Accessibility, Display over other apps, Battery Unrestricted). Pore Settings > PERMISSIONS theke abar dekha jay.
 5. START chapo. Ekhon onno app (WhatsApp, Facebook...) khola thakleo ARCHER shunbe; screen-er upor bhashmaan orb thakbe (tap = mute/unmute, tene soranor jay). Bondho korte app-e STOP.
 Android 13+: Accessibility chalu korte na dile App info > uporer dan-er ⋮ > 'Allow restricted settings' dite hobe (sideload app-er jonno).
 Android Studio thakle android/ folder open kore Build > Build APK.
