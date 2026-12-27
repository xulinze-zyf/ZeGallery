// Test EXIF layout without changing the photo bytes. The simulated legacy engine
// returns the encoded (600 x 300) geometry. The Android callback supplies EXIF.
const {chromium}=require('playwright'),path=require('path'),assert=require('assert/strict');
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROME||'C:/Program Files/Google/Chrome/Application/chrome.exe'});
 const errors=[];
 try{
  const page=await browser.newPage({isMobile:true,hasTouch:true,viewport:{width:360,height:718}});
  page.setDefaultTimeout(4500);
  page.on('pageerror',e=>errors.push(e.message));
  await page.addInitScript(()=>{
   const native=CSS.supports.bind(CSS);
   CSS.supports=(...args)=>args[0]==='image-orientation'?!window.legacy:native(...args);
   window.Phone={snapshot:()=>JSON.stringify({folders:[],items:[1,2].map(id=>({
    id,name:id===1?'样本.JPEG':'文件.png',type:'图片',time:1700000000000-id,liked:false,trash:false,size:13000,albums:[],tags:[],note:''
   }))}),immersive:()=>{}};
  });
  await page.route('https://shiguang.invalid/**',r=>r.request().url().endsWith('.invalid/')?
    r.fulfill({path:path.resolve(__dirname,'../assets/index.html'),contentType:'text/html; charset=utf-8'}):
    r.fulfill({body:'<svg xmlns="http://www.w3.org/2000/svg" width="600" height="300"></svg>',contentType:'image/svg+xml'}));
  await page.goto('https://shiguang.invalid/');
  const open=async(id,legacy)=>{
   await page.evaluate(([id,legacy])=>{window.legacy=legacy;view(id)},[id,legacy]);
   await page.waitForFunction(()=>document.querySelector('.view > img.normal').naturalWidth===600);
   return page.evaluate(()=>new URL($('.view > img.normal').src).searchParams.get('orientation'));
  };
  assert.equal(await open(1,false),null,'native EXIF would be applied twice');
  assert.equal(await open(2,true),null,'unexpected correction of PNG');
  const expect=[[1,0,0,1],[-1,0,0,1],[-1,0,0,-1],[1,0,0,-1],[0,1,1,0],[0,1,-1,0],[0,-1,-1,0],[0,-1,1,0]];
  for(const viewport of [{width:360,height:718},{width:725,height:362}]){
   await page.setViewportSize(viewport);
   for(let ex=1;ex<=8;ex++){
    const request=await open(1,true);
    assert.ok(Number(request)>0);
    const actual=await page.evaluate(([request,ex])=>{
     const el=$('.view > img.normal'),area=el.parentElement;
     if(ex!==1)photoOrientation(Number(request),ex);
     const z=imageZoom(el);fitImage(z,1,0,0);
     const m=new DOMMatrixReadOnly(getComputedStyle(el).transform);
     const bounds=()=>{const a=el.getBoundingClientRect(),b=area.getBoundingClientRect();
      return ['width','height','left','top'].every(k=>Math.abs(a[k]-b[k])<1.1)};
     const normal=bounds();
     fitImage(z,2.5,10000,-10000);
     const w=area.clientWidth,h=area.clientHeight,aspect=ex>=5?.5:2;
     const dx=Math.max(0,(Math.min(w,h*aspect)*2.5-w)/2),dy=Math.max(0,(Math.min(w/aspect,h)*2.5-h)/2);
     const pan=Math.abs(z.x-dx)<1&&Math.abs(z.y+dy)<1;
     fitImage(z,1,0,0);setImmersive(true);const full=bounds();setImmersive(false);
     return {mx:[m.a,m.b,m.c,m.d].map(n=>Math.round(n)||0),normal,pan,full,back:bounds()};
    },[request,ex]);
    assert.deepEqual(actual,{mx:expect[ex-1],normal:true,pan:true,full:true,back:true},'EXIF '+ex+' width '+viewport.width);
   }
  }
  const old=await open(1,true),now=await open(1,true);
  assert.notEqual(old,now);
  await page.evaluate(old=>photoOrientation(+old,6),old);
  assert.equal(await page.locator('.view > img.normal').getAttribute('data-orientation'),null);
  await page.evaluate(()=>dismiss());
  assert.equal(await page.evaluate(()=>zoom),null);
  // A long library must scroll inside main. On Chrome 69 the implicit body
  // grid used to expand beyond the screen, taking both sets of controls with it.
  await page.setViewportSize({width:320,height:568});
  const navigation=await page.evaluate(()=>{
   const item=JSON.parse(Phone.snapshot()).items[0];
   Phone.snapshot=()=>JSON.stringify({folders:[],items:Array.from({length:150},(_,i)=>({...item,id:i+1}))});
   // Model a legacy engine that reverses ties. All 150 imports have the
   // same timestamp, so the latest ID must remain first on both engines.
   const sort=Array.prototype.sort;
   Array.prototype.sort=function(compare){
    if(this.length===150&&this[0]?.type==='图片')this.reverse();
    return sort.call(this,compare);
   };
   try{reload();route('home')}finally{Array.prototype.sort=sort}
   if(!items.every((it,k)=>it.id===150-k))throw Error('Identical timestamps reordered the gallery');
   const visible=el=>{
    const r=el.getBoundingClientRect();
    return r.top>=0&&r.bottom<=innerHeight+1&&r.height>0;
   };
   const contained=main.scrollHeight>main.clientHeight&&visible($('nav'))&&
    getComputedStyle(document.body).display!=='grid'&&document.body.scrollHeight<=innerHeight;
   main.scrollTop=main.scrollHeight;
   const scrolled=main.scrollTop>0&&visible($('nav'));
   view(1);
   return {contained,scrolled,viewer:visible($('.viewer .viewActions'))};
  });
  assert.deepEqual(navigation,{contained:true,scrolled:true,viewer:true});
  assert.deepEqual(errors,[]);
  console.log('All eight EXIF orientations, zoom bounds, immersive portrait and landscape, late replies, native orientation and long-list controls passed');
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
