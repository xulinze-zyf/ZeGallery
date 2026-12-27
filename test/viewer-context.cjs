// Keep a photo in the open sequence while editing it, without leaking it into other grids.
const {chromium}=require('playwright'),path=require('path'),assert=require('assert/strict');
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 const errors=[],misses=[];
 try{
  const page=await browser.newPage({isMobile:true,hasTouch:true,viewport:{width:360,height:720}});
  page.setDefaultTimeout(4000);page.on('pageerror',e=>errors.push(e.message));
  await page.addInitScript(()=>{
   window.resetDb=()=>window.db={folders:['出游'],items:[1,2,3].map(id=>({id,name:'镜头'+id+'.jpg',type:'图片',time:1700000000000-id*1000,
    liked:id<3,albums:[],tags:[id<3?'山':'海'],note:id<3?'河畔':'海边',trash:false,size:50000}))};
   resetDb();
   window.Phone={
    snapshot:()=>JSON.stringify(db),immersive:()=>{},
    update:(op,name,raw)=>{
     const item=db.items[JSON.parse(raw)[0]-1];
     if(op==='add')item.albums.push(name);else if(['love','unlove'].includes(op))item.liked=op==='love';else throw Error(op);
     setTimeout(()=>complete('已保存'),10);
    },
    annotate:(raw,mode,tags,note)=>{
     if(window.fail){window.fail=false;return setTimeout(()=>complete('模拟写入错误',true),10)}
     const item=db.items[JSON.parse(raw)[0]-1];item.tags=tags.split(' ').filter(Boolean);item.note=note;
     setTimeout(()=>complete('已保存'),10);
    },
    save:id=>{
     window.lastSaved=id;waiting(true);
     setTimeout(()=>{
      if(typeof originalSaved==='function')originalSaved('另存测试');
      else complete('另存测试');
     },10);
    }
   };
  });
  await page.route('https://shiguang.invalid/**',r=>r.request().url().endsWith('.invalid/')?
   r.fulfill({path:path.resolve(__dirname,'../assets/index.html'),contentType:'text/html; charset=utf-8'}):
   r.fulfill({path:path.resolve(__dirname,'boat.jpg'),contentType:'image/jpeg'}));
  await page.goto('https://shiguang.invalid/');
  const open=async mode=>{
   await page.evaluate(mode=>{
    route('home');resetDb();reload();privateView=mode==='private';
    if(mode==='liked')filter='喜欢';
    if(mode==='tags'){selectedTags=new Set(['山']);search=true}
    if(mode==='query'){q='河畔';search=true}
    if(mode==='filing')filter='未分类';
    refresh();view(1);
   },mode);
   await page.waitForFunction(()=>document.querySelector('.view > img.normal').naturalWidth);
   await page.evaluate(()=>{window.markedImage=$('.view > img.normal');fitImage(imageZoom(markedImage),2.5,41,7);window.transform=markedImage.style.transform});
  };
  const click=async code=>page.locator('[data-go="'+code+'"]').last().click();
  const check=async (mode,count=2)=>{
   await page.waitForFunction(()=>!busy);
   const data=await page.evaluate(()=>({
    id:viewId,ids:viewerList().map(x=>x.id),grid:shown().map(x=>x.id),old:markedImage.isConnected&&markedImage.style.transform===window.transform,
    text:$('.viewer .line > span')?.textContent,love:$('#love')?.getAttribute('aria-label'),note:$('.noteSummary')?.textContent,
    sheet:!!$('.sheet')
   }));
   if(data.id!==1||!data.old||data.text!=='1 / '+count||data.sheet)misses.push([mode,data]);
   return data;
  };
  for(const mode of ['liked','tags','query','all','filing','export','private']){
   await open(mode);
   if(mode==='tags'||mode==='query'){
    await click('details');await page.fill('#tagField','树');await page.fill('#noteField','公园');
    if(mode==='tags'){
     await page.evaluate(()=>window.fail=true);await page.click('#saveLabels');await page.waitForFunction(()=>!busy);
     assert.equal(await page.inputValue('#tagField'),'树');
    }
    await page.click('#saveLabels');
   }else if(mode==='filing'){await click('assign');await click('put:0')}
   else if(mode==='export'||mode==='private'){
    await click('save');
    if(mode==='private'){await click('close');await click('save');await click('exportPrivate')}
    assert.equal(await page.evaluate(()=>lastSaved),1);
   }else await click('like');
   const narrowed=['liked','tags','query'].includes(mode),data=await check(mode,narrowed?2:3);
   assert.deepEqual(data.grid,narrowed?[2]:mode==='filing'?[2,3]:[1,2,3]);
   if(data.id!==1)continue;
   if(mode==='liked'||mode==='all')assert.equal(data.love,'喜欢');
   if(mode==='tags'||mode==='query')assert.match(data.note,/公园/);
   await click('next');assert.equal(await page.evaluate(()=>viewId),2);
   await click('prev');assert.equal(await page.evaluate(()=>viewId),1);
   await click('close');assert.deepEqual(await page.evaluate(()=>viewerList().map(x=>x.id)),data.grid);
  }
  await open('filing');await click('assign');await click('put:0');await page.waitForFunction(()=>!busy);await click('close');
  await page.evaluate(()=>returnToViewer(1,'出游'));
  assert.deepEqual(await page.evaluate(()=>[viewId,folderPath(),viewerList().length]),[1,'出游',1]);
  await click('close');
  await page.evaluate(()=>{db.items[0].trash=true;reload();returnToViewer(1,'出游')});
  assert.deepEqual(await page.evaluate(()=>[trash,viewId,viewerList().length]),[true,1,1]);
  await click('close');await page.evaluate(()=>{privateView=true;returnToViewer(1,'')});
  assert.equal(await page.evaluate(()=>viewId),null);
  await page.addInitScript(()=>{delete HTMLElement.prototype.inert});
  await page.reload();await open('all');await click('details');
  assert.equal(await page.getByRole('button',{name:'删除',exact:true}).count(),0);
  assert.equal(await page.locator('main').getAttribute('aria-hidden'),'true');
  await page.evaluate(()=>document.querySelector('#love').click());
  assert.equal(await page.evaluate(()=>busy),false);
  await click('close');await click('deleteItem');
  assert.equal(await page.locator('.viewer').getAttribute('aria-hidden'),'true');
  await click('cancelRemoval');assert.equal(await page.locator('.viewer').getAttribute('aria-hidden'),null);
  await click('close');assert.equal(await page.locator('main').getAttribute('aria-hidden'),null);
  assert.deepEqual(errors,[]);assert.deepEqual(misses,[]);
  console.log('PASS viewer context: liked, tags, search, zoom, write retry, filing, export, private cancel, next/back, grid cleanup, resume and legacy dialogs');
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
