// The page reader against made-up shop pages, in a real browser: node app/src/test/js/read_page_check.js (needs Playwright)
const { chromium } = require('playwright'), fs = require('fs'), path = require('path'), assert = require('assert');
const reader = fs.readFileSync(path.join(__dirname, '../../main/res/raw/read_page.js'), 'utf8');
const pic = '<svg xmlns="http://www.w3.org/2000/svg" width="600" height="700"><rect width="600" height="700" fill="#357"/></svg>';
const pages = {
  // no data for search engines; list price struck through; an instalment line; a sponsored product further down
  'https://www.amazon.in/dp/B0MADEUP': [`<title>Studio Max 450, 15 HRS Battery (Black) : Amazon.in: Electronics</title><h1 id="title"><span id="productTitle"> Studio Max 450, 15 HRS Battery (Black) </span></h1>
    <img id="landingImage" src="https://m.media-amazon.com/images/I/61abc._SX300_.jpg" data-old-hires="https://m.media-amazon.com/images/I/61abc._SL1500_.jpg" width="300" height="300">
    <div id="corePriceDisplay_mobile_feature_div"><span class="a-price priceToPay"><span class="a-offscreen"> </span><span aria-hidden="true"><span class="a-price-symbol">₹</span><span class="a-price-whole">2,499</span></span></span>
    <span class="a-price a-text-price"><span class="a-offscreen">₹5,990</span></span></div><div>EMI <b style="font-size:40px">₹121</b></div>`,
    { price: '₹2,499', photo: 'https://m.media-amazon.com/images/I/61abc._SL1500_.jpg', name: 'Studio Max 450, 15 HRS Battery (Black)' }],
  'https://www.amazon.in/dp/B0OTHER': [`<title>Lamp</title><img id="main-image" src="https://m.media-amazon.com/images/I/s.jpg" data-a-dynamic-image='{"https://m.media-amazon.com/images/I/a.jpg":[300,300],"https://m.media-amazon.com/images/I/b.jpg":[900,900]}'>
    <div id="corePrice_feature_div"><span class="a-price"><span class="a-offscreen">₹1,150.00</span></span></div>`, { price: '₹1,150.00', photo: 'https://m.media-amazon.com/images/I/b.jpg' }],
  'https://www.flipkart.com/x/p/itm1': [`<title>Bottle Price in India</title><script type="application/ld+json">[{"@type":"BreadcrumbList"},{"@type":"Product","name":"Steel Bottle","image":"http://rukminim2.flixcart.com/image/128/128/b.jpeg","offers":{"@type":"Offer","price":799,"priceCurrency":"INR"}}]</script><div style="font-size:30px">₹1,299</div>`,
    { price: '799', currency: 'INR', photo: 'http://rukminim2.flixcart.com/image/128/128/b.jpeg', product: true, name: 'Steel Bottle' }],
  // nothing but the page itself: names that change every month, the ₹ in its own piece
  'https://www.meesho.com/s/p/1': [`<title>Kurti</title><meta property="og:image" content="https://www.meesho.com/logo.png"><h1>Blue Kurti</h1><img src="https://images.meesho.com/a/1.jpg" width="360" height="420"><img src="https://images.meesho.com/banner.jpg" width="800" height="600">
    <div><h4 style="font-size:28px"><span style="font-size:18px">₹</span>299</h4><p style="font-size:28px;text-decoration:line-through">₹899</p><span style="font-size:14px">₹50 off on first order</span><span style="font-size:32px;visibility:hidden">₹1</span></div>`,
    { price: '₹299', photo: 'https://images.meesho.com/a/1.jpg', name: 'Blue Kurti' }],
  'https://www.myntra.com/123': [`<title>Buy Jeans | Myntra</title><div><span style="font-size:24px"><strong>₹<!-- -->1299</strong></span><span style="font-size:20px">MRP <s>₹2599</s></span></div>`, { price: '₹1299' }],
  'https://loom.example/products/shirt': [`<title>Shirt</title><meta property="og:price:amount" content="1,899.00"><meta property="og:price:currency" content="INR"><meta property="og:image" content="//cdn.example/shirt.jpg">`, { price: '1,899.00', currency: 'INR', photo: 'https://cdn.example/shirt.jpg' }],
  // an advert for another product on top, larger than the price
  'https://www.shop.example/p/ad': [`<title>Bottle</title><h1>Bottle</h1><a href="/other"><span style="font-size:26px">₹249</span></a><div style="font-size:18px">₹217</div>`, { price: '₹217' }],
  'https://www.shop.example/p/onlyad': [`<title>Bottle</title><h1>Bottle</h1><a href="/other"><b style="font-size:26px">₹249</b></a>`, { price: '' }],
  // sold out, and a page of the shop that isn't a product: no price is better than a wrong one
  'https://www.croma.com/p/9': [`<title>Speaker</title><h1>Speaker</h1><p>Currently unavailable</p><p style="font-size:12px">₹99</p>`, { price: '' }],
  'https://blog.example/post': [`<title>My post</title><p>It cost ₹2,000 in 2019 and I paid by card.</p>`, { price: '', product: false }],
  // films as before
  'https://www.imdb.com/title/tt1/': [`<meta property="og:title" content="Copper Moon (2024)"><meta property="og:image" content="/wide.jpg"><script type="application/ld+json">{"@type":"Movie","name":"Copper Moon","image":{"url":"/poster.jpg"}}</script>`, { title: 'Copper Moon (2024)', poster: 'https://www.imdb.com/poster.jpg', product: false }],
};
(async () => {
  const b = await chromium.launch(), p = await b.newPage({ viewport: { width: 400, height: 800 } });
  await p.route('**/*', r => { const u = r.request().url(); return pages[u] ? r.fulfill({ contentType: 'text/html; charset=utf-8', body: '<!doctype html><meta name="viewport" content="width=device-width">' + pages[u][0] }) : r.fulfill({ contentType: 'image/svg+xml', body: pic }); });
  let bad = 0;
  for (const [u, [, want]] of Object.entries(pages)) {
    await p.goto(u); const got = JSON.parse(await p.evaluate(reader));
    for (const k in want) if (got[k] !== want[k]) { bad++; console.log(`${u}\n  ${k}: wanted ${JSON.stringify(want[k])}, got ${JSON.stringify(got[k])}`); }
  }
  await b.close(); console.log(bad ? `${bad} wrong` : `${Object.keys(pages).length} pages read right`); process.exit(bad ? 1 : 0);
})();
