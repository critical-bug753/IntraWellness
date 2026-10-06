package com.intra.wellness.music;

public class YouTubeJsPayloads {

    public static final String FORCE_PLAY_LOWEST_QUALITY = 
        "(function() {" +
        "  try {" +
        "    var video = document.querySelector('video');" +
        "    if (video) {" +
        "      video.playbackRate = 1.0;" +
        "      video.play().catch(function(e) { console.log('Playback error:', e); });" +
        "    }" +
        "    var qualityBtn = document.querySelector('.ytp-settings-button');" +
        "    if (qualityBtn) qualityBtn.click();" +
        "  } catch (e) { console.error(e); }" +
        "})();";

    public static final String PAUSE_VIDEO =
        "(function() {" +
        "  try {" +
        "    var video = document.querySelector('video');" +
        "    if (video) video.pause();" +
        "  } catch (e) { console.error(e); }" +
        "})();";

    public static final String RESUME_VIDEO =
        "(function() {" +
        "  try {" +
        "    var video = document.querySelector('video');" +
        "    if (video) video.play();" +
        "  } catch (e) { console.error(e); }" +
        "})();";

    public static final String PLAYER_HTML = 
        "<html><body><div id='player'></div><script>" +
        "var tag = document.createElement('script');" +
        "tag.src = 'https://www.youtube.com/iframe_api';" +
        "var firstScriptTag = document.getElementsByTagName('script')[0];" +
        "firstScriptTag.parentNode.insertBefore(tag, firstScriptTag);" +
        "var player;" +
        "function onYouTubeIframeAPIReady() {" +
        "  player = new YT.Player('player', {height: '100%', width: '100%', playerVars: {'vq': 'tiny', 'autoplay': 1, 'controls': 0}});" +
        "}" +
        "function loadVideo(id) { if (player && player.loadVideoById) player.loadVideoById({'videoId': id, 'suggestedQuality': 'small'}); }" +
        "</script></body></html>";

    public static final String SCRAPE_SEARCH_RESULTS = 
        "(function() {" +
        "  try {" +
        "    var results = Array.from(document.querySelectorAll('ytd-video-renderer, ytm-video-with-context-renderer')).map(function(el) {" +
        "      var titleEl = el.querySelector('#video-title, .media-item-headline');" +
        "      var title = titleEl ? titleEl.innerText : 'Unknown';" +
        "      var link = el.querySelector('a#thumbnail, a.media-item-thumbnail-container');" +
        "      var href = link ? link.href : '';" +
        "      var id = href.indexOf('v=') !== -1 ? href.split('v=')[1].split('&')[0] : '';" +
        "      var img = el.querySelector('img');" +
        "      var thumb = img ? img.src : ('https://img.youtube.com/vi/' + id + '/hqdefault.jpg');" +
        "      return { id: id, title: title, artist: 'YouTube Audio', duration: '', thumbnail: thumb };" +
        "    });" +
        "    if (window.AndroidBridge && results.length > 0) {" +
        "      window.AndroidBridge.onSearchResults(JSON.stringify(results));" +
        "    }" +
        "  } catch (e) { console.error(e); }" +
        "})();";

    public static String buildPlayerHtml(String videoId) {
        return "<!DOCTYPE html>\n" +
                "<html>\n" +
                "<head>\n" +
                "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n" +
                "  <style>\n" +
                "    html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000; overflow: hidden; }\n" +
                "    #player { width: 100%; height: 100%; position: absolute; top: 0; left: 0; }\n" +
                "  </style>\n" +
                "</head>\n" +
                "<body>\n" +
                "  <div id=\"player\"></div>\n" +
                "  <script src=\"https://www.youtube.com/iframe_api\"></script>\n" +
                "  <script>\n" +
                "    var player;\n" +
                "    function onYouTubeIframeAPIReady() {\n" +
                "      player = new YT.Player('player', {\n" +
                "        height: '100%',\n" +
                "        width: '100%',\n" +
                "        videoId: '" + videoId + "',\n" +
                "        playerVars: {\n" +
                "          'autoplay': 1,\n" +
                "          'controls': 0,\n" +
                "          'enablejsapi': 1,\n" +
                "          'playsinline': 1,\n" +
                "          'rel': 0,\n" +
                "          'origin': 'https://www.youtube.com',\n" +
                "          'vq': 'tiny'\n" +
                "        },\n" +
                "        events: {\n" +
                "          'onReady': onPlayerReady,\n" +
                "          'onStateChange': onPlayerStateChange,\n" +
                "          'onError': onPlayerError\n" +
                "        }\n" +
                "      });\n" +
                "    }\n" +
                "    function onPlayerReady(event) {\n" +
                "      try {\n" +
                "        event.target.setPlaybackQuality('small');\n" +
                "        event.target.playVideo();\n" +
                "      } catch(e) {}\n" +
                "      if (window.AndroidBridge) window.AndroidBridge.onPlaybackState(true);\n" +
                "    }\n" +
                "    function onPlayerStateChange(event) {\n" +
                "      if (event.data === 1) {\n" + // PLAYING
                "        if (window.AndroidBridge) window.AndroidBridge.onPlaybackState(true);\n" +
                "      } else if (event.data === 2) {\n" + // PAUSED
                "        if (window.AndroidBridge) window.AndroidBridge.onPlaybackState(false);\n" +
                "      } else if (event.data === 0) {\n" + // ENDED
                "        if (window.AndroidBridge) window.AndroidBridge.onTrackEnded();\n" +
                "      }\n" +
                "    }\n" +
                "    function onPlayerError(event) {\n" +
                "      if (window.AndroidBridge) window.AndroidBridge.onPlayerError(event.data);\n" +
                "    }\n" +
                "    function playAudio() {\n" +
                "      if (player && player.playVideo) player.playVideo();\n" +
                "      var v = document.querySelector('video');\n" +
                "      if (v) { v.muted = false; v.play(); }\n" +
                "    }\n" +
                "    function pauseAudio() {\n" +
                "      if (player && player.pauseVideo) player.pauseVideo();\n" +
                "      var v = document.querySelector('video');\n" +
                "      if (v) v.pause();\n" +
                "    }\n" +
                "  </script>\n" +
                "</body>\n" +
                "</html>";
    }

    public static final String PLAY_AUDIO = "javascript:playAudio();";
    public static final String PAUSE_AUDIO = "javascript:pauseAudio();";
}
