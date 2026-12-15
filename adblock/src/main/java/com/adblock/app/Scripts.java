package com.adblock.app;

/** Skrip yang disuntikkan ke browser bawaan. Berbasis heuristik; situs bisa mengubah strukturnya kapan saja. */
final class Scripts {
    static final String YOUTUBE = """
(function(){
 var h=location.hostname;
 if(h.indexOf('youtube.com')<0&&h.indexOf('youtube-nocookie.com')<0)return;
 if(window.__bi)return;window.__bi=1;
 var strip=function(o){try{if(o&&typeof o==='object'){delete o.adPlacements;delete o.playerAds;delete o.adSlots;
   if(o.playerResponse){delete o.playerResponse.adPlacements;delete o.playerResponse.playerAds;delete o.playerResponse.adSlots;}}}catch(e){}return o;};
 var oj=JSON.parse;JSON.parse=function(){return strip(oj.apply(this,arguments));};
 if(window.Response&&Response.prototype.json){var rj=Response.prototype.json;Response.prototype.json=function(){return rj.apply(this,arguments).then(strip);};}
 try{var ipr;Object.defineProperty(window,'ytInitialPlayerResponse',{configurable:true,get:function(){return ipr;},set:function(v){ipr=strip(v);}});}catch(e){}
 var css='ytm-promoted-sparkles-web-renderer,ytm-companion-slot,ytm-promoted-video-renderer,ad-slot-renderer,ytm-ad-slot-renderer,ytm-statement-banner-renderer,ytm-brand-video-singleton-renderer,.ytp-ad-overlay-container,.ytp-ad-module,.video-ads,#player-ads,ytd-ad-slot-renderer,ytd-promoted-sparkles-web-renderer,#masthead-ad{display:none!important}';
 var st=document.createElement('style');st.textContent=css;(document.head||document.documentElement).appendChild(st);
 setInterval(function(){
   var p=document.querySelector('.html5-video-player');var v=document.querySelector('video');
   if(p&&p.classList.contains('ad-showing')){
     if(v){v.muted=true;if(isFinite(v.duration)&&v.duration>0){v.currentTime=v.duration;}v.playbackRate=16;}
     var s=document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button,.ytp-ad-skip-button-container button');
     if(s)s.click();
   }
 },250);
})();
""";

    static final String FACEBOOK = """
(function(){
 var h=location.hostname;
 if(h.indexOf('facebook.com')<0)return;
 if(window.__bf)return;window.__bf=1;
 var re=/(^|\\n)\\s*(Sponsored|Disponsori|Bersponsor)\\s*($|\\n)/;
 function sweep(){
   var items=document.querySelectorAll('[role=article],div[data-pagelet^="FeedUnit"],div[data-ft],article');
   for(var i=0;i<items.length;i++){
     var el=items[i];if(el.__chk)continue;el.__chk=1;
     var t=el.innerText||'';
     if(re.test(t)||el.querySelector('a[href*="/ads/about"],a[href*="ad_id="],[data-ad-preview],[data-ad-comet-preview]')){el.style.display='none';}
   }
 }
 setInterval(sweep,1200);
})();
""";
}
