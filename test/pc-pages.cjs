const {chromium}=require('playwright'),path=require('path'),assert=require('assert/strict');
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 try{
  const p=await browser.newPage({viewport:{width:1140,height:860}}),errors=[];
  p.setDefaultTimeout(8000);p.on('pageerror',e=>errors.push(e.message));
  await p.route('https://pc.invalid/**',route=>route.fulfill({path:path.join(__dirname,'../assets/pc.html'),contentType:'text/html; charset=utf-8'}));
  await p.addInitScript(()=>{
   window.count=100001;window.shareTest=true;window.added=new Set();
   window.fetch=async url=>{
    if(url==='/library'){
     const files=window.shareTest?Array.from({length:window.count},(_,i)=>({id:i+1,type:'视频',
      name:'视频'+(i+1)+'.mp4',size:2048,albums:window.added.has(i+1)?['春游']:[]})):[];
     return new Response(JSON.stringify({share:window.shareTest,defaultFolder:'春游',library:{folders:['春游'],items:files}}));
    }
    if(url.startsWith('/add?')){window.added.add(Number(new URL(url,location.href).searchParams.get('id')));return new Response('{}')}
    throw Error(url);
   };
  });
  await p.goto('https://pc.invalid/');await p.waitForSelector('#recent a');
  const names=()=>p.locator('#recent a').evaluateAll(nodes=>nodes.map(a=>a.download));
  const shown=await names();assert.equal(shown.length,80);assert.equal(shown[0],'视频100001.mp4');
  assert.equal(await p.textContent('#pcPage'),'1 / 1251 页 · 100001 项');
  const next=p.getByRole('button',{name:'下一页',exact:true});
  await next.click();assert.equal((await names())[0],'视频99921.mp4');
  await p.locator('#recent').evaluate(el=>el.scrollTop=810);
  await p.locator('#recent .item').nth(14).locator('button').click();
  await p.waitForFunction(()=>document.querySelectorAll('#recent button').length===79);
  assert(await p.locator('#recent').evaluate(el=>el.scrollTop>0));
  await p.fill('#pcSearch','春游');assert.deepEqual(await names(),['视频99907.mp4']);
  await p.fill('#pcSearch','频100000.MP4');assert.deepEqual(await names(),['视频100000.mp4']);
  await p.fill('#pcSearch','没有该文件');assert.deepEqual(await names(),[]);assert(await next.isDisabled());
  await p.fill('#pcSearch','');await next.click();
  await p.evaluate(async()=>{window.count=83;await load()});
  assert.deepEqual(await names(),['视频3.mp4','视频2.mp4','视频1.mp4']);assert(await next.isDisabled());
  await p.getByRole('button',{name:'上一页'}).click();assert.equal((await names()).length,80);
  for(const width of [320,375,720,1000]){
   await p.setViewportSize({width,height:640});
   assert(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),'overflow '+width);
  }
  await p.locator('#library').screenshot({path:path.resolve(process.argv[2]||'scratch','pc-pages.png')});
  await p.fill('#pcSearch','视频');await p.evaluate(async()=>{window.shareTest=false;await load()});
  assert.equal(await p.locator('#library').textContent(),'');assert.equal(await p.evaluate(()=>pcQuery),'');
  assert.deepEqual(errors,[]);console.log('PC: 100001 files, at most 80 rows, paging, folder assignment, search, scroll, refresh, narrow screen and send-only reset passed');
 }finally{await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1});
