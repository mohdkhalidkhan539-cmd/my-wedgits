// Run inside a page that LinkSnapper has opened: what the page is about, as JSON.
// Checked with made-up shop pages by app/src/test/js/read_page_check.js.
(function () {
  function meta(k) { var e = document.querySelector('meta[property="' + k + '"],meta[name="' + k + '"],meta[itemprop="' + k + '"]'); return e ? (e.content || '') : ''; }
  function full(u) { try { return u ? new URL(u, location.href).href : ''; } catch (e) { return ''; } }
  function list(x) { return x == null ? [] : [].concat(x); }
  function first(l, f) { for (var i = 0; i < l.length; i++) { var r = f(l[i]); if (r) return r; } return null; }
  // ---- what the page tells search engines
  var data = [];
  document.querySelectorAll('script[type="application/ld+json"]').forEach(function (s) {
    try { data.push(JSON.parse(s.textContent.replace('/* <![CDATA[ */', '').replace('/* ]]> */', ''))); } catch (e) { }
  });
  function find(x, type) {
    if (!x || typeof x !== 'object') return null;
    if (Array.isArray(x)) return first(x, function (y) { return find(y, type); });
    return type.test(list(x['@type']).join(',')) ? x : find(x['@graph'], type) || find(x.mainEntity, type);
  }
  function picture(x) { return first(list(x), function (i) { return typeof i === 'string' ? i : i && (picture(i.url) || i.contentUrl); }) || ''; }

  // ---- films: the poster
  var film = find(data, /Movie|TVSeries|TVSeason|CreativeWorkSeries/);
  var poster = full(film && picture(film.image)) || full(meta('og:image') || meta('twitter:image'));

  // ---- shops: the price and the product's photo
  function offer(x) {
    return first(list(x), function (o) {
      if (!o || typeof o !== 'object') return null;
      var p = o.price != null && o.price !== '' ? o.price : o.lowPrice;
      return p != null && p !== '' && parseFloat(String(p).replace(/[^\d.]/g, '')) > 0 ? [String(p), String(o.priceCurrency || '')] : offer(o.priceSpecification) || offer(o.offers);
    });
  }
  function seen(e) { var r = e.getBoundingClientRect(); return r.width > 0 && r.height > 0 && getComputedStyle(e).visibility !== 'hidden'; }
  function struck(e) { for (var i = 0; e && e !== document.body && i < 5; i++, e = e.parentElement) { if (/^(DEL|S|STRIKE)$/.test(e.tagName) || /line-through/.test(getComputedStyle(e).textDecorationLine)) return true; } return false; }
  function words(e) { return (e.textContent || '').replace(/\s+/g, ' ').trim(); }
  var MONEY = /^(₹|rs\.?|inr|\$|€|£|aed)\s?\d[\d,.]*$/i;
  // the amount a shop writes largest is what you pay; the old price is struck through, offers and instalments are small,
  // and an advert's price (Flipkart puts one above the product) is part of a link to that other product
  function largest() {
    var best = null, size = 0;
    var all = document.body ? document.body.getElementsByTagName('*') : [];
    for (var i = 0; i < all.length && i < 12000; i++) {
      var e = all[i], t = e.childElementCount > 6 ? '' : e.textContent;
      if (!t || t.length > 40) continue;
      t = words(e);
      if (t.length > 16 || !MONEY.test(t) || e.closest('a[href]') || !seen(e) || struck(e) || first([].slice.call(e.children), function (c) { return struck(c); })) continue;
      if (e.getBoundingClientRect().top + scrollY > 3000) continue;
      // the size of its figures, not of a small ₹ in front
      var s = parseFloat(getComputedStyle(e).fontSize) || 0;
      list([].slice.call(e.children)).forEach(function (c) { if (/\d{2}/.test(c.textContent)) s = Math.max(s, parseFloat(getComputedStyle(c).fontSize) || 0); });
      if (s > size + 0.5) { best = t; size = s; }
    }
    return size >= 13 ? best : null;
  }
  // Amazon says nothing to search engines: the price it charges has its own name on the page
  function amazon() {
    if (!/(^|\.)amazon\./.test(location.hostname)) return null;
    return first(['.priceToPay', '.apexPriceToPay', '#corePriceDisplay_mobile_feature_div .a-price:not(.a-text-price)', '#corePriceDisplay_desktop_feature_div .a-price:not(.a-text-price)', '#corePrice_feature_div .a-price:not(.a-text-price)', '#priceblock_dealprice', '#priceblock_ourprice', '#kindle-price', '#price'], function (q) {
      return first([].slice.call(document.querySelectorAll(q)), function (e) {
        var off = e.querySelector('.a-offscreen'), whole = e.querySelector('.a-price-whole'), sign = e.querySelector('.a-price-symbol');
        var t = off && /\d/.test(off.textContent) ? words(off) : whole ? words(sign || { textContent: '' }) + words(whole).replace(/[^\d,]/g, '') : words(e);
        return /\d/.test(t) && t.length < 24 ? t : null;
      });
    });
  }
  function photo() {
    var a = document.querySelector('#landingImage,#main-image,#imgBlkFront,#ebooksImgBlkFront,#imgTagWrapperId img,#image-block img,#imageBlock_feature_div img');
    if (a && /(^|\.)amazon\./.test(location.hostname)) {
      var u = a.getAttribute('data-old-hires') || a.getAttribute('data-a-hires');
      if (!u) try { var sizes = JSON.parse(a.getAttribute('data-a-dynamic-image') || '{}'); u = Object.keys(sizes).sort(function (x, y) { return sizes[y][0] - sizes[x][0]; })[0]; } catch (e) { }
      if (u || /^http/.test(a.src)) return full(u || a.src);
    }
    var og = meta('og:image') || meta('twitter:image');
    var said = picture(product && product.image) || first(list(product && product.hasVariant), function (v) { return picture(v && v.image); });
    if (said) return full(said);
    if (og && !/logo|icon|sprite|default|placeholder/i.test(og)) return full(og);
    var best = '', area = 40000;
    [].slice.call(document.images).forEach(function (i) {
      var r = i.getBoundingClientRect(), n = r.width * r.height, k = r.width / (r.height || 1), u = i.currentSrc || i.src;
      if (n > area && k > 0.4 && k < 2 && r.top + scrollY < 1500 && /^http/.test(u) && !/logo|banner|sprite|\.svg/i.test(u) && seen(i)) { best = u; area = n; }
    });
    return best;
  }
  var product = find(data, /\b(Product|ProductGroup|IndividualProduct|ProductModel)\b/);
  var told = amazon();
  var p = told ? [told, ''] : product && (offer(product.offers) || first(list(product.hasVariant), function (v) { return v && offer(v.offers); }));
  if (!p) first([['product:sale_price:amount', 'product:price:currency'], ['product:price:amount', 'product:price:currency'], ['og:price:amount', 'og:price:currency']], function (k) { if (meta(k[0])) p = [meta(k[0]), meta(k[1])]; return p; });
  if (!p) { var ip = document.querySelector('[itemprop="price"]'), ic = document.querySelector('[itemprop="priceCurrency"]'); if (ip) { var v = ip.getAttribute('content') || words(ip); if (/\d/.test(v)) p = [v, ic ? ic.getAttribute('content') || words(ic) : '']; } }
  if (!p) { var l = largest(); if (l) p = [l, '']; }
  var h1 = document.querySelector('#productTitle,#title,h1');
  return JSON.stringify({
    title: meta('og:title') || document.title || '', desc: meta('og:description') || meta('description') || '', poster: poster,
    product: !!product, name: (product && typeof product.name === 'string' && product.name) || (h1 ? words(h1).slice(0, 300) : ''), price: p ? p[0] : '', currency: p ? p[1] : '', photo: photo(),
  });
})();
