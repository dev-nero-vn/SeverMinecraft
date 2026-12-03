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
  waydroid:{title:"Android / Waydroid",icon:"◇"},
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
 if(app==="files")return '<div class="ld-toolbar"><button data-file-action="new">＋ Thư mục mới</button><button data-file-action="upload">↑ Tải lên</button><button data-file-action="delete">Xóa mục</button><input type="file" data-file-input hidden><span style="margin-left:auto;font-size:9px;color:#92a8be">/home/tideus</span></div><div class="ld-file-layout"><aside class="ld-file-sidebar"><button class="active">⌂ Home</button><button>▣ Desktop</button><button>↓ Downloads</button><button>▰ Documents</button><button>◩ Pictures</button><button>◫ Trash</button></aside><div class="ld-file-main"><div class="ld-file-grid" data-file-grid></div><p class="micro" data-file-message>Thư mục thử nghiệm chạy trong trình duyệt. Dữ liệu này chưa nằm trên Cloud disk.</p></div></div>';
 if(app==="chrome"||app==="coccoc")return '<div class="ld-browser"><div class="ld-browser-toolbar"><button data-browser-back>←</button><button data-browser-forward>→</button><button data-browser-reload>↻</button><input data-browser-address value="https://www.google.com" aria-label="Địa chỉ trang web"><button data-browser-go>Đi</button><button data-browser-open>↗</button></div><div class="ld-browser-page"><div class="ld-appicon '+(app==="chrome"?"chrome":"coccoc")+'" style="margin:auto">'+(app==="chrome"?"◉":"C")+'</div><h2>'+(app==="chrome"?"Google Chrome":"Cốc Cốc")+'</h2><p>Trình duyệt trong desktop TIDEUS · giao diện thử nghiệm</p><div class="ld-browser-shortcuts"><button data-shortcut="https://www.google.com">Google</button><button data-shortcut="https://www.youtube.com">YouTube</button><button data-shortcut="https://github.com">GitHub</button></div><div class="ld-browser-note">Bản web test chưa có Chromium chạy bên trong. Nút ↗ sẽ mở địa chỉ trong tab trình duyệt thật của bạn. Khi kết nối Linux host, cửa sổ này sẽ được thay bằng luồng remote desktop.</div></div></div>';
 if(app==="waydroid")return '<div class="ld-waydroid"><p class="ld-kicker">ANDROID CONTAINER</p><h3 style="font-size:20px;margin:5px 0">Waydroid</h3><p>Android trong Linux Desktop · source 1.6.3</p><div class="ld-android-status"><span>● Linux host: chưa kết nối</span><span>Binder: chưa kiểm tra</span><span>Android image: chưa khởi tạo</span></div><div class="ld-android-apps"><button data-android-app="browser"><span class="ld-appicon chrome">◉</span>Browser</button><button data-android-app="files"><span class="ld-appicon files">▰</span>Files</button><button data-android-app="settings"><span class="ld-appicon settings">⚙</span>Settings</button><button data-android-app="install"><span class="ld-appicon android">＋</span>Cài APK</button></div><p style="margin-top:20px">Đây là màn hình mô phỏng. APK chỉ được cài thật khi Linux host đã khởi tạo Waydroid và có kết nối backend.</p></div>';
 if(app==="terminal")return '<div class="ld-terminal"><div class="ld-terminal-output" data-terminal-output>TIDEUS Linux Terminal [preview]\\nKhông phải shell Linux thật trong giai đoạn web test.\\nGõ help để xem các lệnh mô phỏng.\\n</div><form class="ld-terminal-line" data-terminal-form><b>tideus@ubuntu:~$</b><input data-terminal-input autocomplete="off" spellcheck="false" aria-label="Terminal command"></form></div>';
 if(app==="settings")return '<div class="ld-panel"><p class="ld-kicker">SYSTEM PREFERENCES</p><h3>Settings</h3><p>Cấu hình desktop dự kiến khi Linux host kết nối.</p><div class="ld-settings-list"><label class="ld-setting"><span>Hiệu năng mặc định</span><select><option>Cân bằng · 4 vCPU / 8GB</option><option>Hiệu năng cao · 8 vCPU / 16GB</option></select></label><label class="ld-setting"><span>Độ phân giải</span><select><option>1600 × 900</option><option>1920 × 1080</option><option>1280 × 720</option></select></label><label class="ld-setting"><span>Giao diện</span><b>Dark · TIDEUS</b></label><label class="ld-setting"><span>Linux host</span><b>Chưa kết nối</b></label><label class="ld-setting"><span>Waydroid</span><b>Đang chờ host</b></label></div></div>';
 return '<div class="ld-panel"><h3>Application</h3><p>Preview only.</p></div>';
}
function makeDraggable(win){
 const bar=win.querySelector(".ld-titlebar");let drag=null;
 bar.addEventListener("pointerdown",e=>{
   if(e.target.closest("button")||win.classList.contains("maximized"))return;
   const r=win.getBoundingClientRect();drag={x:e.clientX-r.left,y:e.clientY-r.top};bar.setPointerCapture(e.pointerId);
 });
 bar.addEventListener("pointermove",e=>{
   if(!drag)return;const x=Math.max(0,Math.min(window.innerWidth-win.offsetWidth,e.clientX-drag.x));const y=Math.max(50,Math.min(window.innerHeight-win.offsetHeight-65,e.clientY-drag.y));
   win.style.left=x+"px";win.style.top=y+"px";win.style.transform="none";
 });
 bar.addEventListener("pointerup",()=>drag=null);
}
function wireApp(win,app){
 if(app==="files"){
  const key="tideus-fs-preview";let items=[];
  try{items=JSON.parse(localStorage.getItem(key)||"null")||[{name:"Desktop",type:"folder"},{name:"Documents",type:"folder"},{name:"Downloads",type:"folder"},{name:"Pictures",type:"folder"},{name:"Welcome.txt",type:"file"}];}catch(e){items=[];}
  const grid=win.querySelector("[data-file-grid]"),msg=win.querySelector("[data-file-message]");
  const draw=()=>{grid.innerHTML=items.map((x,i)=>'<button class="ld-file-item" data-index="'+i+'"><span class="glyph">'+(x.type==="folder"?"📁":"📄")+'</span><b>'+escapeHtml(x.name)+'</b></button>').join("");};
  draw();
  grid.addEventListener("click",e=>{const b=e.target.closest("[data-index]");if(b){grid.querySelectorAll(".ld-file-item").forEach(x=>x.classList.remove("selected"));b.classList.add("selected");}});
  win.querySelectorAll("[data-file-action]").forEach(b=>b.addEventListener("click",()=>{
   const act=b.dataset.fileAction;
   if(act==="new"){const name=prompt("Tên thư mục mới:","New Folder");if(name&&name.trim()){items.push({name:name.trim(),type:"folder"});localStorage.setItem(key,JSON.stringify(items));draw();msg.textContent="Đã tạo thư mục trong dữ liệu preview của trình duyệt.";}}
   if(act==="delete"){const selected=grid.querySelector(".selected");if(!selected){notify("Chưa chọn mục","Chọn một tệp hoặc thư mục trước.");return;}const idx=Number(selected.dataset.index);items.splice(idx,1);localStorage.setItem(key,JSON.stringify(items));draw();msg.textContent="Đã xóa mục khỏi dữ liệu preview.";}
   if(act==="upload")win.querySelector("[data-file-input]").click();
  }));
  win.querySelector("[data-file-input]").addEventListener("change",e=>{const f=e.target.files[0];if(f){items.push({name:f.name,type:"file"});localStorage.setItem(key,JSON.stringify(items));draw();msg.textContent="Đã thêm tên tệp vào danh sách preview; nội dung chưa được tải lên Cloud.";notify("Đã chọn tệp",f.name+" chưa được truyền lên máy chủ.");}e.target.value="";});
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
   win.querySelectorAll("[data-android-app]").forEach(b=>b.onclick=()=>{
    if(b.dataset.androidApp==="install"){const picker=document.createElement("input");picker.type="file";picker.accept=".apk";picker.onchange=()=>{if(picker.files[0])notify("Đã chọn APK",picker.files[0].name+" — chưa cài vì chưa có Waydroid host.");};picker.click();}
    else notify("Waydroid preview","Android app sẽ mở khi Waydroid khởi tạo thành công trên Linux host.");
   });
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