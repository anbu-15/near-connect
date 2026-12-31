package com.nearconnect.controller;

import com.nearconnect.dto.InviteDtos;
import com.nearconnect.exception.ApiException;
import com.nearconnect.service.InviteService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

@RestController
public class WebInvitePageController {

    private final InviteService inviteService;

    public WebInvitePageController(InviteService inviteService) {
        this.inviteService = inviteService;
    }

    @GetMapping(value = "/c/{token}", produces = MediaType.TEXT_HTML_VALUE)
    public String invitePage(@PathVariable String token) {
        if (!token.matches("^[A-Za-z0-9_-]{10,48}$")) {
            return unavailableHtml("This NearConnect invite link is invalid.");
        }
        String safeToken = HtmlUtils.htmlEscape(token);
        try {
            InviteDtos.PublicInviteInfoResponse info = inviteService.getPublicInvite(token);
            String safeName = HtmlUtils.htmlEscape(info.inviterDisplayName());
            if (!"PENDING".equals(info.status())) {
                return unavailableHtml("This NearConnect invite is " + info.status().toLowerCase() + ".");
            }
            return buildInviteHtml(safeName, safeToken);
        } catch (ApiException ex) {
            return unavailableHtml("This NearConnect invite link is invalid or has expired.");
        }
    }

    private static String unavailableHtml(String message) {
        String safeMsg = HtmlUtils.htmlEscape(message);
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="utf-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1" />
                  <title>NearConnect Invite</title>
                  <style>
                    body { font-family: system-ui, -apple-system, sans-serif; background: #f5f6fa; margin: 0; padding: 24px; color: #1b1c20; }
                    .card { max-width: 420px; margin: 48px auto; background: #fff; border-radius: 18px; padding: 24px; box-shadow: 0 8px 24px rgba(0,0,0,0.08); text-align: center; }
                  </style>
                </head>
                <body>
                  <div class="card">
                    <h2>NearConnect</h2>
                    <p>%s</p>
                  </div>
                </body>
                </html>
                """.formatted(safeMsg);
    }

    private static String buildInviteHtml(String inviterName, String token) {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="utf-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1" />
                  <title>Connect with %s · NearConnect</title>
                  <style>
                    * { box-sizing: border-box; }
                    body { font-family: system-ui, -apple-system, sans-serif; background: #f4f5fb; margin: 0; padding: 20px; color: #191c24; }
                    .card { max-width: 430px; margin: 24px auto; background: #fff; border-radius: 20px; padding: 24px; box-shadow: 0 10px 30px rgba(34, 41, 80, 0.1); }
                    h1 { font-size: 22px; margin: 0 0 8px; }
                    .sub { color: #525866; font-size: 14px; line-height: 1.45; margin: 0 0 20px; }
                    label { display: block; font-size: 13px; font-weight: 600; margin: 12px 0 6px; }
                    input[type="text"] { width: 100%%; padding: 12px; border-radius: 10px; border: 1px solid #cfd4e2; font-size: 16px; }
                    .check { display: flex; gap: 10px; align-items: center; margin: 16px 0; font-size: 14px; }
                    .btn { width: 100%%; border: 0; border-radius: 12px; padding: 13px 16px; font-size: 16px; font-weight: 600; cursor: pointer; margin-top: 10px; text-decoration: none; display: inline-block; text-align: center; }
                    .primary { background: #3f51b5; color: #fff; }
                    .secondary { background: #eef0f7; color: #2b3040; }
                    .err { color: #c62828; font-size: 14px; margin-top: 10px; display: none; }
                    .hidden { display: none; }
                    .handle { font-size: 20px; font-weight: 700; color: #3f51b5; margin: 12px 0; }
                  </style>
                </head>
                <body>
                  <div class="card">
                    <div id="formView">
                      <h1>%s wants to connect</h1>
                      <p class="sub">No app download needed. Instagram usernames are only shared if you accept. 18+ only.</p>
                      <label for="displayName">Your Name</label>
                      <input id="displayName" type="text" maxlength="40" placeholder="Alex" />
                      <label for="ig">Your Instagram Username</label>
                      <input id="ig" type="text" maxlength="30" placeholder="username (without @)" />
                      <label class="check">
                        <input id="adult" type="checkbox" />
                        <span>I confirm I am 18 years or older</span>
                      </label>
                      <div id="err" class="err"></div>
                      <button class="btn primary" onclick="acceptInvite()">Accept & Share Instagram</button>
                      <button class="btn secondary" onclick="declineInvite()">Decline</button>
                    </div>
                    <div id="acceptedView" class="hidden">
                      <h1>Connected!</h1>
                      <p class="sub">You and <span id="peerName"></span> shared Instagram usernames:</p>
                      <div id="peerHandle" class="handle"></div>
                      <a id="igLink" class="btn primary" href="#" target="_blank" rel="noopener">Open Instagram</a>
                    </div>
                    <div id="declinedView" class="hidden">
                      <h1>Declined</h1>
                      <p class="sub">No problem — nothing was shared.</p>
                    </div>
                  </div>
                  <script>
                    const token = "%s";
                    function showErr(msg) {
                      const el = document.getElementById("err");
                      el.textContent = msg;
                      el.style.display = "block";
                    }
                    async function acceptInvite() {
                      const displayName = document.getElementById("displayName").value.trim();
                      const ig = document.getElementById("ig").value.trim().replace(/^@/, "");
                      const adultConfirmed = document.getElementById("adult").checked;
                      if (!adultConfirmed) return showErr("Please confirm you are 18 or older.");
                      if (displayName.length < 2) return showErr("Enter your display name (at least 2 chars).");
                      if (!/^[a-zA-Z0-9._]{1,30}$/.test(ig)) return showErr("Enter a valid Instagram username.");
                      try {
                        const res = await fetch("/api/invites/public/" + encodeURIComponent(token) + "/accept", {
                          method: "POST",
                          headers: { "Content-Type": "application/json" },
                          body: JSON.stringify({ adultConfirmed, displayName, instagramUsername: ig })
                        });
                        const data = await res.json();
                        if (!res.ok) return showErr(data.message || "Could not connect.");
                        document.getElementById("formView").classList.add("hidden");
                        document.getElementById("acceptedView").classList.remove("hidden");
                        document.getElementById("peerName").textContent = data.inviterDisplayName;
                        document.getElementById("peerHandle").textContent = "@" + data.inviterInstagramUsername;
                        document.getElementById("igLink").href = "https://instagram.com/" + encodeURIComponent(data.inviterInstagramUsername);
                      } catch (e) {
                        showErr("Network error. Please try again.");
                      }
                    }
                    async function declineInvite() {
                      await fetch("/api/invites/public/" + encodeURIComponent(token) + "/decline", { method: "POST" });
                      document.getElementById("formView").classList.add("hidden");
                      document.getElementById("declinedView").classList.remove("hidden");
                    }
                  </script>
                </body>
                </html>
                """.formatted(inviterName, inviterName, token);
    }
}
