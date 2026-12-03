(function(){
"use strict";
const $=s=>document.querySelector(s);
const STORE="tideus-web-test-v2";
let currentMachineId=null, topZ=30, previewTick=0;
const desktop=$("#linux-desktop");
function readMachines(){try{const v=JSON.parse(localStorage.getItem(STORE)||"{}");return Array.isArray(v.machines)?v.machines:[];}catch(e){return [];}}
function currentMachine(){return readMachines().find(m=>m.id===currentMachineId);}
function fmtTime(){return new Date().toLocaleTimeString("vi-VN",{hour:"2-digit",minute:"2-digit",second:"2-digit"});}
function notify(title,message){
 const host=$("#ld-toasts");if(!host)return;
 const n=document.createElement("div");n.className="ld-toast";n.innerHTML="<b>"+escapeHtml(title)+"</b><br>"+escapeHtml(message);host.appendChild(n);setTimeout(()=>n.remove(),3600);
}
function escapeHtml(s){return String(s).replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));}
window.openLinuxDesktop=function(id){
 const machines=readMachines();let m=machines.find(x=>x.id===id);
 if(!m){notify("Không tìm thấy máy","Hãy tạo máy Linux trước.");return;}
 currentMachineId=id;
 $("#ld-machine-name").textContent=m.name;
 $("#ld-welcome-machine").textContent=m.image+" · "+m.cpu+" vCPU · "+m.ram+"GB RAM";
 $("#ld-resource").textContent=m.cpu+" vCPU · "+m.ram+"GB RAM · "+m.disk+"GB";
 $("#ld-machine-status").textContent=m.image+" · "+(m.status==="running"?"Đang chạy":"Đã dừng");
 desktop.hidden=false;document.body.style.overflow="hidden";
 $("#ld-window-stage").innerHTML="";$("#ld-start-menu").hidden=true;
 $("#ld-clock").textContent=fmtTime();
};
function closeDesktop(){
 desktop.hidden=true;document.body.style.overflow="";
 $("#ld-start-menu").hidden=true;
 // Important: returning to manager never stops the VM.
 notify("Đã quay lại quản lý","Máy Linux vẫn giữ trạng thái chạy.");
}
$("#ld-back").addEventListener("click",closeDesktop);
$("#ld-start-power").addEventListener("click",()=>{closeDesktop();});
$("#ld-start-button").addEventListener("click",()=>{$("#ld-start-menu").hidden=!$("#ld-start-menu").hidden;});
$("#ld-clock").textContent=fmtTime();
setInterval(()=>{if(!desktop.hidden)$("#ld-clock").textContent=fmtTime();},1000);

function appMeta(app){
 return ({
  files:{title:"Files · Home",icon:"▰"},
  chrome:{title:"Google Chrome",icon:"◉"},
  coccoc:{title:"Cốc Cốc",icon:"C"},
  waydroid:{title:"Android Manager",icon:"◇"},
  terminal:{title:"Terminal",icon:">_"},
  settings:{title:"Settings",icon:"⚙"}
 })[app]||{title:"Application",icon:"T"};
}
function openWindow(app){
 $("#ld-start-menu").hidden=true;
 const meta=appMeta(app), id="ld-win-"+app+"-"+Date.now();
 const win=document.createElement("section");win.className="ld-window";win.dataset.app=app;win.style.zIndex=++topZ;
 win.innerHTML='<header class="ld-titlebar"><span class="ld-win-icon">'+meta.icon+'</span><b class="ld-win-title">'+meta.title+'</b><div class="ld-win-controls"><button data-win="min" title="Thu nhỏ">—</button><button data-win="max" title="Phóng to">□</button><button class="close" data-win="close" title="Đóng">×</button></div></header><div class="ld-window-content">'+appContent(app)+'</div>';
 $("#ld-window-stage").appendChild(win);
 win.addEventListener("pointerdown",()=>{win.style.zIndex=++topZ;});
 win.querySelectorAll("[data-win]").forEach(btn=>btn.addEventListener("click",()=>{
   if(btn.dataset.win==="close")win.remove();
   if(btn.dataset.win==="min")win.classList.toggle("minimized");
   if(btn.dataset.win==="max")win.classList.toggle("maximized");
 }));
 makeDraggable(win);
 wireApp(win,app);
}
function appContent(app){
 if(app==="files")return '<div class="ld-toolbar"><button data-file-action="up">↶ Lên</button><button data-file-action="open">Mở</button><button data-file-action="new">＋ Thư mục mới</button><button data-file-action="upload">↑ Tải lên</button><button data-file-action="rename">Đổi tên</button><button data-file-action="download">↓ Tải xuống</button><button data-file-action="delete">Xóa mục</button><input type="file" data-file-input hidden multiple><span data-file-path style="margin-left:auto;font-size:9px;color:#92a8be">/home/tideus</span></div><div class="ld-file-layout"><aside class="ld-file-sidebar"><button class="active" data-dir="Home">⌂ Home</button><button data-dir="Home/Desktop">▣ Desktop</button><button data-dir="Home/Downloads">↓ Downloads</button><button data-dir="Home/Documents">▰ Documents</button><button data-dir="Home/Pictures">◩ Pictures</button><button data-dir="Home/Trash">◫ Trash</button></aside><div class="ld-file-main"><div class="ld-file-grid" data-file-grid></div><p class="micro" data-file-message>Nhấp đúp vào thư mục để mở. Tệp tải lên được lưu trong bộ nhớ trình duyệt.</p></div></div>';
 if(app==="chrome"||app==="coccoc")return '<div class="ld-browser"><div class="ld-browser-toolbar"><button data-browser-back>←</button><button data-browser-forward>→</button><button data-browser-reload>↻</button><input data-browser-address value="https://www.google.com" aria-label="Địa chỉ trang web"><button data-browser-go>Đi</button><button data-browser-open>↗</button></div><div class="ld-browser-page"><div class="ld-appicon '+(app==="chrome"?"chrome":"coccoc")+'" style="margin:auto">'+(app==="chrome"?"◉":"C")+'</div><h2>'+(app==="chrome"?"Google Chrome":"Cốc Cốc")+'</h2><p>Trình duyệt trong desktop TIDEUS · giao diện thử nghiệm</p><div class="ld-browser-shortcuts"><button data-shortcut="https://www.google.com">Google</button><button data-shortcut="https://www.youtube.com">YouTube</button><button data-shortcut="https://github.com">GitHub</button></div><div class="ld-browser-note">Bản web test chưa có Chromium chạy bên trong. Nút ↗ sẽ mở địa chỉ trong tab trình duyệt thật của bạn. Khi kết nối Linux host, cửa sổ này sẽ được thay bằng luồng remote desktop.</div></div></div>';
 if(app==="waydroid")return '<div class="am-shell"><div class="am-heading"><div><div class="am-eyebrow">TIDEUS VIRTUAL DEVICE CENTER</div><h2>Android Manager</h2><p>Quản lý nhiều Android instance độc lập trên cùng một Linux host</p></div><div class="am-host-pill"><i></i><span data-am-host>Linux Host: chưa kết nối</span></div></div><div class="am-toolbar"><label class="am-search">⌕ <input data-am-search placeholder="Tìm thiết bị hoặc cấu hình..." autocomplete="off"></label><button class="am-primary" type="button" data-am-new>＋ Tạo máy Android</button></div><div class="am-overview"><div><small>TỔNG CẤU HÌNH</small><b data-am-count>0 cấu hình</b></div><div><small>ANDROID ĐANG CHẠY</small><b>Chưa xác định</b></div><div><small>LINUX HOST</small><b>Chưa kết nối</b></div></div><div class="am-host-warning"><b>Host Android chưa sẵn sàng</b><p>Giao diện quản lý đã có. Chưa có Linux host agent để tạo LXC, cấp Binder, lưu dữ liệu riêng và truyền màn hình. Không có máy nào được báo chạy giả.</p></div><div class="am-section-title"><b>Thiết bị Android</b><span>Cấu hình đã lưu trên trình duyệt</span></div><div class="am-device-grid" data-am-list></div><div class="am-empty" data-am-empty><div class="am-empty-icon">▣</div><b>Chưa có cấu hình Android</b><p>Tạo cấu hình riêng cho từng thiết bị. Khi Linux host được kết nối, mới có thể khởi tạo máy Android thật.</p><button type="button" data-am-empty-new>＋ Tạo cấu hình đầu tiên</button></div><div class="am-dialog" data-am-dialog hidden><div class="am-dialog-backdrop" data-am-close></div><form class="am-dialog-card" data-am-form><div class="am-dialog-head"><div><div class="am-eyebrow">ANDROID INSTANCE</div><h3 data-am-dialog-title>Tạo cấu hình Android</h3></div><button type="button" data-am-close aria-label="Đóng">×</button></div><label>Tên thiết bị<input name="name" maxlength="32" required placeholder="Android 01"></label><div class="am-form-grid"><label>Phiên bản Android<select name="android"><option>Android 13</option><option>Android 16</option></select></label><label>Image<select name="image"><option value="VANILLA">VANILLA</option><option value="GAPPS">GAPPS</option></select></label><label>CPU dự kiến<select name="cpu"><option value="1">1 vCPU</option><option value="2">2 vCPU</option><option value="4">4 vCPU</option></select></label><label>RAM dự kiến<select name="ram"><option value="2">2 GB</option><option value="4">4 GB</option><option value="6">6 GB</option><option value="8">8 GB</option></select></label><label>Dữ liệu dự kiến<select name="disk"><option value="16">16 GB</option><option value="32">32 GB</option><option value="64">64 GB</option><option value="128">128 GB</option></select></label></div><p class="am-form-note">Đây mới là cấu hình dự kiến, chưa cấp CPU/RAM/disk thật. Tài nguyên chỉ được cấp khi host xác nhận khởi tạo thành công.</p><div class="am-dialog-actions"><button type="button" data-am-close>Hủy</button><button class="am-primary" type="submit">Lưu cấu hình</button></div></form></div></div>';
 if(app==="terminal")return '<div class="ld-terminal"><div class="ld-terminal-output" data-terminal-output>TIDEUS Linux Terminal [preview]\\nKhông phải shell Linux thật trong giai đoạn web test.\\nGõ help để xem các lệnh mô phỏng.\\n</div><form class="ld-terminal-line" data-terminal-form><b>tideus@ubuntu:~$</b><input data-terminal-input autocomplete="off" spellcheck="false" aria-label="Terminal command"></form></div>';
 if(app==="settings")return '<div class="ld-panel"><p class="ld-kicker">SYSTEM PREFERENCES</p><h3>Settings</h3><p>Cấu hình desktop dự kiến khi Linux host kết nối.</p><div class="ld-settings-list"><label class="ld-setting"><span>Hiệu năng mặc định</span><select><option>Cân bằng · 4 vCPU / 8GB</option><option>Hiệu năng cao · 8 vCPU / 16GB</option></select></label><label class="ld-setting"><span>Độ phân giải</span><select><option>1600 × 900</option><option>1920 × 1080</option><option>1280 × 720</option></select></label><label class="ld-setting"><span>Giao diện</span><b>Dark · TIDEUS</b></label><label class="ld-setting"><span>Linux host</span><b>Chưa kết nối</b></label><label class="ld-setting"><span>Waydroid</span><b>Đang chờ host</b></label></div></div>';
 return '<div class="ld-panel"><h3>Application</h3><p>Preview only.</p></div>';
}
function makeDraggable(win){
  const bar=win.querySelector(".ld-titlebar"),stage=$("#ld-window-stage");let drag=null;
  bar.addEventListener("pointerdown",e=>{
    if(e.target.closest("button")||win.classList.contains("maximized"))return;
    const r=win.getBoundingClientRect();drag={x:e.clientX-r.left,y:e.clientY-r.top};bar.setPointerCapture(e.pointerId);
  });
  bar.addEventListener("pointermove",e=>{
    if(!drag)return;
    const sr=stage.getBoundingClientRect();
    const x=Math.max(8,Math.min(stage.clientWidth-win.offsetWidth-8,e.clientX-sr.left-drag.x));
    const y=Math.max(8,Math.min(stage.clientHeight-win.offsetHeight-8,e.clientY-sr.top-drag.y));
    win.style.left=x+"px";win.style.top=y+"px";win.style.transform="none";
  });
  bar.addEventListener("pointerup",()=>drag=null);
  bar.addEventListener("pointercancel",()=>drag=null);
 }
 async function wireApp(win,app){
   if(app==="files"){
   const key="tideus-fs-structure-v3",dbName="tideus-files-db";
   const seed={"Home":[
    {name:"Desktop",type:"folder",id:"folder-desktop"},
    {name:"Documents",type:"folder",id:"folder-documents"},
    {name:"Downloads",type:"folder",id:"folder-downloads"},
    {name:"Pictures",type:"folder",id:"folder-pictures"},
    {name:"Trash",type:"folder",id:"folder-trash"},
    {name:"Welcome.txt",type:"file",id:"welcome-file",size:78}
   ],"Home/Desktop":[],"Home/Documents":[],"Home/Downloads":[],"Home/Pictures":[],"Home/Trash":[]};
   let fs;
   try{
    fs=JSON.parse(localStorage.getItem(key)||"null");
    if(!fs){const legacy=JSON.parse(localStorage.getItem("tideus-fs-preview")||"null");fs=JSON.parse(JSON.stringify(seed));if(Array.isArray(legacy))fs.Home=legacy.concat(fs.Home.filter(x=>!legacy.some(y=>y.name===x.name)));}
   }catch(e){fs=JSON.parse(JSON.stringify(seed));}
   ["Home","Home/Desktop","Home/Documents","Home/Downloads","Home/Pictures","Home/Trash"].forEach(p=>{if(!Array.isArray(fs[p]))fs[p]=seed[p]||[];});
   let current="Home",selected=null;
   const grid=win.querySelector("[data-file-grid]"),msg=win.querySelector("[data-file-message]"),pathLabel=win.querySelector("[data-file-path]"),picker=win.querySelector("[data-file-input]");
   const persist=()=>{try{localStorage.setItem(key,JSON.stringify(fs));return true;}catch(e){notify("Không thể lưu","Bộ nhớ trình duyệt đã đầy.");return false;}};
   const dbReady=new Promise(resolve=>{
    if(!("indexedDB" in window)){resolve(null);return;}
    const req=indexedDB.open(dbName,1);
    req.onupgradeneeded=()=>{if(!req.result.objectStoreNames.contains("blobs"))req.result.createObjectStore("blobs");};
    req.onsuccess=()=>resolve(req.result);req.onerror=()=>resolve(null);
   });
   const blobAction=async(mode,id,blob)=>{
    const db=await dbReady;if(!db)return null;
    return new Promise(resolve=>{try{
     const tx=db.transaction("blobs",mode),store=tx.objectStore("blobs");let req;
     if(mode==="readwrite"&&blob)req=store.put(blob,id);else if(mode==="readwrite")req=store.delete(id);else req=store.get(id);
     tx.oncomplete=()=>resolve(req&&req.result!==undefined?req.result:true);
     tx.onerror=()=>resolve(null);tx.onabort=()=>resolve(null);
    }catch(e){resolve(null);}});
   };
   const here=()=>fs[current]||(fs[current]=[]);
   const itemSelected=()=>selected===null?null:here()[selected];
   const parent=path=>path.includes("/")?path.slice(0,path.lastIndexOf("/")):"Home";
   const draw=()=>{
    pathLabel.textContent="/home/tideus"+(current==="Home"?"":current.slice(4));
    const list=here();
    grid.innerHTML=list.length?list.map((x,i)=>'<button class="ld-file-item" data-index="'+i+'" title="'+escapeHtml(x.name)+'"><span class="glyph">'+(x.type==="folder"?"📁":"📄")+'</span><b>'+escapeHtml(x.name)+'</b><small>'+(x.type==="folder"?"Thư mục":(x.size?Math.max(1,Math.round(x.size/1024))+" KB":"Tệp"))+'</small></button>').join(""):'<div class="micro" style="padding:24px">Thư mục này đang trống.</div>';
    win.querySelectorAll("[data-dir]").forEach(b=>b.classList.toggle("active",b.dataset.dir===current));selected=null;
   };
   const downloadItem=async item=>{
    if(!item||item.type==="folder"){notify("Chọn một tệp","Thư mục không thể tải xuống trực tiếp.");return;}
    let blob=await blobAction("readonly",item.id);
    if(!blob&&item.id==="welcome-file")blob=new Blob(["Chào mừng đến với TIDEUS LINUX!"],{type:"text/plain;charset=utf-8"});
    if(!blob){notify("Không tìm thấy dữ liệu","Tệp này chưa có nội dung được lưu trong trình duyệt.");return;}
    const url=URL.createObjectURL(blob),a=document.createElement("a");a.href=url;a.download=item.name;document.body.appendChild(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),1500);
   };
   const openItem=item=>{
    if(!item)return;
    if(item.type==="folder"){current=current+"/"+item.name;if(!Array.isArray(fs[current]))fs[current]=[];draw();msg.textContent="Đang mở thư mục "+item.name+".";}
    else downloadItem(item);
   };
   draw();
   grid.addEventListener("click",e=>{const b=e.target.closest("[data-index]");if(!b)return;selected=Number(b.dataset.index);grid.querySelectorAll(".ld-file-item").forEach(x=>x.classList.toggle("selected",x===b));});
   grid.addEventListener("dblclick",e=>{const b=e.target.closest("[data-index]");if(!b)return;selected=Number(b.dataset.index);openItem(itemSelected());});
   win.querySelectorAll("[data-dir]").forEach(b=>b.addEventListener("click",()=>{current=b.dataset.dir;draw();msg.textContent="Đã mở "+b.textContent.trim()+".";}));
   win.querySelectorAll("[data-file-action]").forEach(b=>b.addEventListener("click",async()=>{
    const act=b.dataset.fileAction;
    if(act==="up"){if(current!=="Home"){current=parent(current);draw();msg.textContent="Đã quay lại thư mục cha.";}return;}
    if(act==="open"){const item=itemSelected();if(!item){notify("Chưa chọn mục","Chọn thư mục hoặc tệp trước.");return;}openItem(item);return;}
    if(act==="new"){
     const name=prompt("Tên thư mục mới:","New Folder");if(!name||!name.trim())return;const clean=name.trim();
     if(/[\\/]/.test(clean)){notify("Tên không hợp lệ","Tên thư mục không được chứa dấu / hoặc \\ .");return;}
     if(here().some(x=>x.name.toLowerCase()===clean.toLowerCase())){notify("Tên đã tồn tại","Hãy chọn tên khác.");return;}
     here().push({name:clean,type:"folder",id:"dir-"+Date.now()});fs[current+"/"+clean]=[];persist();draw();msg.textContent="Đã tạo thư mục "+clean+".";
    }
    if(act==="rename"){
     const item=itemSelected();if(!item){notify("Chưa chọn mục","Chọn một tệp hoặc thư mục trước.");return;}
     const name=prompt("Tên mới:",item.name);if(!name||!name.trim())return;const clean=name.trim();
     if(/[\\/]/.test(clean)||here().some(x=>x!==item&&x.name.toLowerCase()===clean.toLowerCase())){notify("Tên không hợp lệ","Tên bị trùng hoặc chứa dấu /.");return;}
     const old=item.name;item.name=clean;
     if(item.type==="folder"){
      const oldPath=current+"/"+old,newPath=current+"/"+clean;
      Object.keys(fs).filter(p=>p===oldPath||p.startsWith(oldPath+"/")).forEach(p=>{fs[newPath+p.slice(oldPath.length)]=fs[p];delete fs[p];});
     }
     persist();draw();msg.textContent="Đã đổi tên thành "+clean+".";
    }
    if(act==="download")downloadItem(itemSelected());
    if(act==="delete"){
     const item=itemSelected();if(!item){notify("Chưa chọn mục","Chọn một tệp hoặc thư mục trước.");return;}
     if(!confirm("Chuyển "+item.name+" vào Thùng rác?"))return;
     here().splice(selected,1);
     if(current!=="Home/Trash"){if(!Array.isArray(fs["Home/Trash"]))fs["Home/Trash"]=[];fs["Home/Trash"].push(item);}
     else{if(item.type==="file")await blobAction("readwrite",item.id);if(item.type==="folder")Object.keys(fs).filter(p=>p===current+"/"+item.name||p.startsWith(current+"/"+item.name+"/")).forEach(p=>delete fs[p]);}
     persist();draw();msg.textContent="Đã xử lý mục đã chọn.";
    }
    if(act==="upload")picker.click();
   }));
   picker.addEventListener("change",async e=>{
    const files=Array.from(e.target.files||[]);let added=0;
    for(const file of files){
     const id="file-"+Date.now()+"-"+Math.random().toString(36).slice(2,8);
     const saved=await blobAction("readwrite",id,file);
     if(saved!==null){here().push({name:file.name,type:"file",id,size:file.size,mime:file.type||"application/octet-stream"});added++;}
    }
    persist();draw();msg.textContent="Đã thêm "+added+" tệp vào "+current+".";if(files.length&&!added)notify("Không lưu được tệp","Trình duyệt không cấp bộ nhớ tệp IndexedDB.");e.target.value="";
   });
   const welcome=await blobAction("readonly","welcome-file");
   if(!welcome)await blobAction("readwrite","welcome-file",new Blob(["Chào mừng đến với TIDEUS LINUX!\nĐây là tệp mẫu của trình quản lý tệp."],{type:"text/plain;charset=utf-8"}));
  }
if(app==="chrome"||app==="coccoc"){
  const addr=win.querySelector("[data-browser-address]");
  const open=()=>{let url=addr.value.trim();if(!/^https?:\/\//i.test(url))url="https://"+url;try{const parsed=new URL(url);if(!["http:","https:"].includes(parsed.protocol))throw new Error();window.open(parsed.href,"_blank","noopener");}catch(e){notify("Địa chỉ không hợp lệ","Nhập một URL http hoặc https.");}};
  win.querySelector("[data-browser-go]").onclick=open;win.querySelector("[data-browser-open]").onclick=open;
  win.querySelector("[data-browser-reload]").onclick=()=>notify("Làm mới","Bản test không nhúng Chromium thật.");
  win.querySelectorAll("[data-shortcut]").forEach(b=>b.onclick=()=>{addr.value=b.dataset.shortcut;open();});
  addr.addEventListener("keydown",e=>{if(e.key==="Enter")open();});
 }
 if(app==="terminal"){
  const form=win.querySelector("[data-terminal-form]"),input=win.querySelector("[data-terminal-input]"),out=win.querySelector("[data-terminal-output]");
  form.addEventListener("submit",e=>{e.preventDefault();const cmd=input.value.trim();if(!cmd)return;let result="";
   const c=cmd.toLowerCase();
   if(c==="help")result="help  ls  pwd  whoami  uname -a  free -h  df -h  date  clear";
   else if(c==="ls")result="Desktop  Documents  Downloads  Pictures  Videos";
   else if(c==="pwd")result="/home/tideus";
   else if(c==="whoami")result="tideus";
   else if(c==="uname -a")result="Linux tideus-ubuntu 6.x-preview x86_64 GNU/Linux (simulated)";
   else if(c==="free -h")result="Mem: 8Gi total · 2.1Gi used · 5.9Gi available (sample only)";
   else if(c==="df -h")result="Filesystem  Size  Used  Avail\\nTIDEUS-DATA  500G  8G  492G (sample only)";
   else if(c==="date")result=new Date().toString();
   else if(c==="clear"){out.textContent="";input.value="";return;}
   else result="Lệnh chưa có trong shell mô phỏng. Khi kết nối Linux host, terminal thật sẽ chạy trên máy chủ.";
   out.textContent+="\\ntideus@ubuntu:~$ "+cmd+"\\n"+result+"\\n";input.value="";out.scrollTop=out.scrollHeight;
  });
 }
 if(app==="waydroid"){
   const KEY="tideus-android-device-configs-v1";
   const list=win.querySelector("[data-am-list]"),search=win.querySelector("[data-am-search]");
   const count=win.querySelector("[data-am-count]"),empty=win.querySelector("[data-am-empty]");
   const modal=win.querySelector("[data-am-dialog]"),form=win.querySelector("[data-am-form]");
   const hostLabel=win.querySelector("[data-am-host]");
   let editing=null,configs=[];
   try{const saved=JSON.parse(localStorage.getItem(KEY)||"[]");configs=Array.isArray(saved)?saved:[];}catch(e){configs=[];}
   const save=()=>{try{localStorage.setItem(KEY,JSON.stringify(configs));return true;}catch(e){notify("Không thể lưu","Bộ nhớ trình duyệt không đủ chỗ lưu cấu hình.");return false;}};
   const render=()=>{
    const q=(search.value||"").trim().toLowerCase();
    const visible=configs.filter(x=>!q||(x.name+" "+x.android+" "+x.image).toLowerCase().includes(q));
    count.textContent=configs.length+" cấu hình";
    hostLabel.textContent="Linux Host: chưa kết nối";
    empty.hidden=visible.length!==0;
    list.innerHTML=visible.map(x=>'<article class="am-device-card" data-am-card="'+escapeHtml(x.id)+'"><div class="am-card-head"><div class="am-device-icon">▣</div><div class="am-device-title"><b>'+escapeHtml(x.name)+'</b><small>'+escapeHtml(x.android)+' · '+escapeHtml(x.image)+'</small></div><span class="am-state am-state-pending">CHỜ HOST</span></div><div class="am-device-spec"><span><b>'+escapeHtml(x.cpu)+'</b><small>vCPU</small></span><span><b>'+escapeHtml(x.ram)+' GB</b><small>RAM</small></span><span><b>'+escapeHtml(x.disk)+' GB</b><small>Disk</small></span></div><div class="am-device-notice">Đã lưu cấu hình · Android container chưa được tạo vì Linux host chưa kết nối.</div><div class="am-card-actions"><button type="button" data-am-action="start" data-id="'+escapeHtml(x.id)+'">▶ Khởi tạo thật</button><button type="button" data-am-action="edit" data-id="'+escapeHtml(x.id)+'">⚙ Cấu hình</button><button type="button" data-am-action="duplicate" data-id="'+escapeHtml(x.id)+'">⧉ Nhân bản</button><button type="button" class="am-danger" data-am-action="remove" data-id="'+escapeHtml(x.id)+'">Xóa</button></div></article>').join("");
   };
   const showModal=item=>{
    editing=item?item.id:null;
    form.elements.name.value=item?item.name:"Android "+String(configs.length+1).padStart(2,"0");
    form.elements.android.value=item?item.android:"Android 13";
    form.elements.image.value=item?item.image:"VANILLA";
    form.elements.cpu.value=item?item.cpu:"2";
    form.elements.ram.value=item?item.ram:"4";
    form.elements.disk.value=item?item.disk:"32";
    win.querySelector("[data-am-dialog-title]").textContent=item?"Cấu hình thiết bị":"Tạo cấu hình Android";
    modal.hidden=false;
   };
   const hideModal=()=>{modal.hidden=true;editing=null;};
   win.querySelector("[data-am-new]").addEventListener("click",()=>showModal(null));
   win.querySelector("[data-am-empty-new]").addEventListener("click",()=>showModal(null));
   win.querySelectorAll("[data-am-close]").forEach(b=>b.addEventListener("click",hideModal));
   form.addEventListener("submit",e=>{
    e.preventDefault();
    const name=form.elements.name.value.trim();
    if(!name){notify("Thiếu tên máy","Nhập tên cho cấu hình Android.");return;}
    const duplicate=configs.some(x=>x.name.toLowerCase()===name.toLowerCase()&&x.id!==editing);
    if(duplicate){notify("Tên đã tồn tại","Mỗi cấu hình cần một tên riêng.");return;}
    const data={id:editing||("cfg-"+Date.now()+"-"+Math.random().toString(36).slice(2,7)),name,android:form.elements.android.value,image:form.elements.image.value,cpu:form.elements.cpu.value,ram:form.elements.ram.value,disk:form.elements.disk.value,createdAt:editing?(configs.find(x=>x.id===editing)?.createdAt||Date.now()):Date.now(),state:"configuration-only"};
    if(editing)configs=configs.map(x=>x.id===editing?data:x);else configs.push(data);
    if(save()){render();hideModal();notify(editing?"Đã cập nhật cấu hình":"Đã lưu cấu hình","Chưa tạo container Android. Cần kết nối Linux host trước.");}
   });
   search.addEventListener("input",render);
   list.addEventListener("click",e=>{
    const b=e.target.closest("[data-am-action]");if(!b)return;
    const item=configs.find(x=>x.id===b.dataset.id);if(!item)return;
    const act=b.dataset.amAction;
    if(act==="edit"){showModal(item);return;}
    if(act==="start"){notify("Linux host chưa kết nối","Chưa thể tạo hoặc khởi động Android container thật.");return;}
    if(act==="duplicate"){
     let n=2,newName=item.name+" (bản sao)";
     while(configs.some(x=>x.name.toLowerCase()===newName.toLowerCase()))newName=item.name+" (bản sao "+n+++")";
     configs.push({...item,id:"cfg-"+Date.now()+"-"+Math.random().toString(36).slice(2,7),name:newName,createdAt:Date.now()});
     if(save()){render();notify("Đã nhân bản cấu hình","Bản sao vẫn chờ Linux host để tạo Android thật.");}return;
    }
    if(act==="remove"){
     if(!confirm("Xóa cấu hình "+item.name+"?"))return;
     configs=configs.filter(x=>x.id!==item.id);save();render();notify("Đã xóa cấu hình","Không có Android container thật nào bị tác động.");return;
    }
   });
   render();
  }
}
document.addEventListener("click",e=>{
 const b=e.target.closest("[data-ld-app]");if(b){openWindow(b.dataset.ldApp);return;}
 if(e.target.id==="ld-start-menu")$("#ld-start-menu").hidden=true;
});
function refreshMiniScreens(){
 previewTick++;
 const machines=readMachines();
 document.querySelectorAll(".machine[data-id]").forEach(card=>{
  const id=card.dataset.id,m=machines.find(x=>x.id===id);if(!m)return;
  let box=card.querySelector(".machine-screen-preview");
  if(!box){box=document.createElement("div");box.className="machine-screen-preview";const metrics=card.querySelector(".metrics");if(metrics)metrics.after(box);else card.insertBefore(box,card.querySelector(".actions"));}
  const status=m.status==="running"?"DESKTOP ONLINE":"MÁY ĐANG TẮT";
  box.innerHTML='<div class="preview-left"><b>'+escapeHtml(m.name)+' · '+status+'</b><small>Desktop snapshot preview · refresh mỗi 5 giây</small></div><div class="preview-apps"><span>▰</span><span>◉</span><span>◇</span></div><span class="preview-time">'+fmtTime()+' · #'+previewTick+'</span>';
 });
}
refreshMiniScreens();setInterval(refreshMiniScreens,5000);
document.addEventListener("visibilitychange",()=>{if(!document.hidden)refreshMiniScreens();});

/* Input preference: touch by default, optional virtual mouse pointer. */
(function(){
 const modeButton=$("#ld-input-mode");
 const workspace=$("#ld-workspace");
 const cursor=$("#ld-mouse-cursor");
 if(!modeButton||!workspace||!cursor)return;
 let mode=localStorage.getItem("tideus-input-mode")==="mouse"?"mouse":"touch";
 let pointerDown=false;
 function applyMode(){
  workspace.classList.toggle("mouse-mode",mode==="mouse");
  workspace.classList.toggle("touch-mode",mode==="touch");
  modeButton.setAttribute("aria-pressed",mode==="mouse"?"true":"false");
  modeButton.textContent=mode==="mouse"?"➤ Chuột":"☝ Cảm ứng";
  modeButton.title=mode==="mouse"?"Đang dùng chuột ảo. Bấm để chuyển về cảm ứng.":"Đang thao tác chạm trực tiếp. Bấm để bật chuột ảo.";
  cursor.style.display=mode==="mouse"?"block":"none";
  localStorage.setItem("tideus-input-mode",mode);
 }
 function moveCursor(e){
  if(mode!=="mouse")return;
  const r=workspace.getBoundingClientRect();
  const x=Math.max(2,Math.min(r.width-22,e.clientX-r.left));
  const y=Math.max(2,Math.min(r.height-28,e.clientY-r.top));
  cursor.style.left=x+"px";cursor.style.top=y+"px";
  cursor.style.transform="translate(0,0)";
 }
 modeButton.addEventListener("click",()=>{
  mode=mode==="touch"?"mouse":"touch";
  applyMode();
  notify(mode==="mouse"?"Đã bật chuột ảo":"Đã tắt chuột ảo",mode==="mouse"?"Kéo ngón tay để di chuyển con trỏ; chạm để nhấn.":"Chạm trực tiếp vào biểu tượng và cửa sổ.");
 });
 workspace.addEventListener("pointerdown",e=>{pointerDown=true;moveCursor(e);},{passive:true});
 workspace.addEventListener("pointermove",e=>{if(pointerDown||e.pointerType!=="mouse")moveCursor(e);},{passive:true});
 ["pointerup","pointercancel","pointerleave"].forEach(name=>workspace.addEventListener(name,()=>{pointerDown=false;},{passive:true}));
 applyMode();
})();

/* Five-second desktop preview cards. This is a locally rendered preview, not a real remote screenshot. */
(function(){
 let previewTick=0;
 function fmt(){return new Date().toLocaleTimeString("vi-VN",{hour:"2-digit",minute:"2-digit"});}
 function escape(s){return String(s).replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));}
 function draw(){
  previewTick++;
  let machines=[];
  try{const obj=JSON.parse(localStorage.getItem(STORE)||"{}");machines=Array.isArray(obj.machines)?obj.machines:[];}catch(e){}
  document.querySelectorAll(".machine[data-id]").forEach(card=>{
   const id=card.dataset.id,m=machines.find(x=>x.id===id);if(!m)return;
   let box=card.querySelector(".machine-screen-preview");
   if(!box){
    box=document.createElement("button");
    box.type="button";box.className="machine-screen-preview";
    box.setAttribute("aria-label","Mở màn hình Linux "+m.name);
    const metrics=card.querySelector(".metrics");
    if(metrics)metrics.after(box);else card.insertBefore(box,card.querySelector(".actions"));
   }
   const online=m.status==="running";
   box.innerHTML=
    '<div class="preview-left"><b>'+escape(m.name)+' · '+(online?"DESKTOP ĐANG CHẠY":"MÁY ĐANG TẮT")+'</b>'+
    '<small>Linux Desktop · cập nhật '+fmt()+'</small></div>'+
    '<div class="preview-apps"><span>▰</span><span>◉</span><span>◇</span></div>'+
    '<span class="preview-open">'+(online?"MỞ MÀN HÌNH":"XEM DESKTOP")+'</span>'+
    '<div class="preview-taskbar"><span>◈</span><span>▰</span><span>◉</span><span>◇</span><small>Ubuntu · '+fmt()+'</small></div>';
   box.onclick=()=>window.openLinuxDesktop(id);
  });
 }
 draw();
 setInterval(draw,5000);
 document.addEventListener("visibilitychange",()=>{if(!document.hidden)draw();});
 // Web navigation and browser close never send a stop command.
 window.addEventListener("pagehide",()=>{});
})();

})();