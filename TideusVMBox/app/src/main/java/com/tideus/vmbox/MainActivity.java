package com.tideus.vmbox;

import android.app.*;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.text.Editable;
import android.text.TextWatcher;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

public class MainActivity extends Activity {
    private static final int BG=0xFFF4F6FA, WHITE=0xFFFFFFFF, INK=0xFF20283A;
    private static final int MUTED=0xFF8490A3, LINE=0xFFE3E8F0, BLUE=0xFF477DE8;
    private static final int MINT=0xFF33B993, ORANGE=0xFFE5A24A;
    private SharedPreferences prefs;
    private JSONArray devices;
    private LinearLayout content, bottom;
    private String page="devices", selectedFilter="Tất cả";
    private final Set<Integer> selected = new HashSet<>();
    private boolean selectionMode=false;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs=getSharedPreferences("tideus_vmbox",MODE_PRIVATE);
        try { devices=new JSONArray(prefs.getString("devices","[]")); }
        catch(Exception e){ devices=new JSONArray(); }
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(WHITE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        buildShell();
        show("devices");
    }

    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private GradientDrawable shape(int color,int radius,int stroke){
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),stroke); return d;
    }
    private GradientDrawable gradient(int a,int b,int radius){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});
        d.setCornerRadius(dp(radius)); return d;
    }
    private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
    private TextView txt(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private void addText(LinearLayout p,String s,int size,int color,boolean bold,int bottom){
        TextView t=txt(s,size,color,bold);LinearLayout.LayoutParams q=lp(-1,-2);q.bottomMargin=dp(bottom);p.addView(t,q);
    }
    private void gap(LinearLayout p,int h){View v=new View(this);p.addView(v,lp(1,h));}
    private LinearLayout card(){LinearLayout c=col();c.setPadding(dp(14),dp(14),dp(14),dp(14));c.setBackground(shape(WHITE,18,LINE));return c;}
    private TextView pill(String s,int fg,int bg){
        TextView t=txt(s,10,fg,true);t.setPadding(dp(9),dp(6),dp(9),dp(6));t.setBackground(shape(bg,30,0));return t;
    }
    private TextView btn(String s,boolean primary){
        TextView t=txt(s,14,primary?WHITE:INK,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(13),dp(12),dp(13),dp(12));
        t.setBackground(shape(primary?BLUE:0xFFF0F3F8,13,primary?0:LINE));t.setClickable(true);t.setFocusable(true);return t;
    }
    private void buildShell(){
        LinearLayout root=col();root.setBackgroundColor(BG);
        LinearLayout header=row();header.setPadding(dp(18),dp(12),dp(18),dp(9));
        LinearLayout brand=col();addText(brand,"TIDEUS VM BOX",18,INK,true,1);addText(brand,"CLOUD PHONE MANAGER",9,MUTED,true,0);
        header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        TextView avatar=txt("T",16,WHITE,true);avatar.setGravity(Gravity.CENTER);avatar.setBackground(gradient(0xFF517FEA,0xFF7A9EF1,30));header.addView(avatar,lp(38,38));
        root.addView(header);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);content=col();content.setPadding(dp(16),dp(8),dp(16),dp(24));scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        bottom=row();bottom.setGravity(Gravity.CENTER);bottom.setPadding(dp(7),dp(6),dp(7),dp(8));bottom.setBackgroundColor(WHITE);
        root.addView(bottom,lp(-1,66));setContentView(root);
    }
    private void nav(){
        bottom.removeAllViews();
        String[][] tabs={{"▦","Thiết bị","devices"},{"＋","Tạo máy","create"},{"☁","Cloud","cloud"},{"⚙","Tôi","profile"}};
        for(String[] a:tabs){
            LinearLayout item=col();item.setGravity(Gravity.CENTER);
            boolean active=page.equals(a[2]);
            item.addView(txt(a[0],19,active?BLUE:MUTED,true));item.addView(txt(a[1],10,active?BLUE:MUTED,active));
            item.setOnClickListener(v->show(a[2]));
            bottom.addView(item,new LinearLayout.LayoutParams(0,-1,1));
        }
    }
    private void show(String p){page=p;nav();content.removeAllViews();selected.clear();selectionMode=false;
        switch(p){case "devices":devicesPage();break;case "create":createPage();break;case "cloud":cloudPage();break;case "profile":profilePage();break;case "viewer":viewerPage();break;}
    }
    private void heading(String small,String title,String desc){
        addText(content,small.toUpperCase(Locale.ROOT),10,BLUE,true,5);
        addText(content,title,26,INK,true,5);
        addText(content,desc,12,MUTED,false,14);
    }
    private void persist(){prefs.edit().putString("devices",devices.toString()).apply();}
    private JSONObject getDevice(int index){try{return devices.getJSONObject(index);}catch(Exception e){return null;}}
    private void devicesPage(){
        heading("MY CLOUD DEVICES","Thiết bị của tôi","Quản lý nhiều Android cloud phone trong cùng một nơi.");
        LinearLayout actions=row();
        TextView filter=btn("☷  "+selectedFilter,false);
        filter.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Lọc thiết bị")
            .setItems(new String[]{"Tất cả","Đã lưu cấu hình","Đang chạy (Cloud)","Đang dừng (Cloud)"},(d,w)->{selectedFilter=new String[]{"Tất cả","Đã lưu cấu hình","Đang chạy (Cloud)","Đang dừng (Cloud)"}[w];show("devices");}).show());
        actions.addView(filter,new LinearLayout.LayoutParams(0,dp(43),1));
        TextView batch=btn(selectionMode?"Hủy chọn":"Chọn nhiều",false);batch.setOnClickListener(v->{selectionMode=!selectionMode;selected.clear();devicesPage();});
        LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,dp(43),1);q.leftMargin=dp(8);actions.addView(batch,q);
        content.addView(actions);gap(content,12);
        LinearLayout top=row();top.addView(pill(devices.length()+" MÁY ĐÃ TẠO",0xFF3567C9,0xFFE8F0FF),new LinearLayout.LayoutParams(0,-2,1));
        TextView add=btn("＋ Thêm máy",true);add.setOnClickListener(v->show("create"));top.addView(add,lp(128,42));content.addView(top);gap(content,14);
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextSize(13);search.setTextColor(INK);search.setHintTextColor(MUTED);search.setHint("⌕  Tìm tên cloud phone");search.setPadding(dp(13),0,dp(13),0);search.setBackground(shape(WHITE,12,LINE));content.addView(search,lp(-1,46));gap(content,13);
        LinearLayout list=col();content.addView(list);
        Runnable render=()->{
            list.removeAllViews();
            String term=search.getText().toString().toLowerCase(Locale.ROOT);
            int shown=0;
            for(int i=0;i<devices.length();i++){
                JSONObject o=getDevice(i);if(o==null)continue;
                String name=o.optString("name","Cloud Phone "+(i+1));
                if(!name.toLowerCase(Locale.ROOT).contains(term))continue;
                if(!"Tất cả".equals(selectedFilter)&&!"Đã lưu cấu hình".equals(selectedFilter))continue;
                list.addView(deviceCard(o,i));gap(list,11);shown++;
            }
            if(shown==0){
                LinearLayout empty=card();empty.setGravity(Gravity.CENTER_HORIZONTAL);empty.setPadding(dp(18),dp(25),dp(18),dp(25));
                TextView icon=txt("☁",34,BLUE,true);icon.setGravity(Gravity.CENTER);empty.addView(icon);gap(empty,8);
                addText(empty,devices.length()==0?"Chưa có cloud phone nào":"Không tìm thấy thiết bị",17,INK,true,5);
                addText(empty,"Nhấn “Thêm máy” để tạo cấu hình riêng. Khi Cloud Host được kết nối, danh sách máy đang chạy sẽ đồng bộ từ máy chủ.",12,MUTED,false,12);
                TextView create=btn("＋  Tạo cloud phone",true);create.setOnClickListener(v->show("create"));empty.addView(create);list.addView(empty);
            }
        };
        render.run();
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){render.run();}public void afterTextChanged(Editable e){}});
        if(selectionMode){gap(content,8);TextView group=btn("Điều khiển nhóm ("+selected.size()+")",true);group.setOnClickListener(v->groupAction());content.addView(group);}
        notice(content,"TRẠNG THÁI CLOUD","Các thẻ hiện tại là cấu hình đã lưu trên ứng dụng, không phải phiên Android đang chạy. Chỉ Cloud API thật mới cung cấp preview trực tiếp, trạng thái Running và thời gian hoạt động.");
    }
    private LinearLayout deviceCard(JSONObject o,int index){
        String name=o.optString("name","Cloud Phone "+(index+1));
        String os=o.optString("os","Android 16");
        String spec=o.optInt("cpu",4)+" Core  •  "+o.optInt("ram",6)+" GB RAM  •  "+o.optInt("disk",32)+" GB";
        boolean keepAlive=o.optBoolean("always_on",false);
        String networkMode=o.optString("network_mode","Tự động theo Cloud Host");
        LinearLayout outer=card();
        LinearLayout head=row();
        TextView checkbox=txt(selectionMode?(selected.contains(index)?"☑":"□"):"●",17,selectionMode?BLUE:0xFFB6C1D0,true);
        checkbox.setOnClickListener(v->{if(selected.contains(index))selected.remove(index);else selected.add(index);devicesPage();});
        head.addView(checkbox,lp(28,30));
        LinearLayout titles=col();addText(titles,name,15,INK,true,2);addText(titles,os+"  •  "+spec,10,MUTED,false,2);addText(titles,(o.optBoolean("isolated",true)?"ID RIÊNG  •  ":"")+(keepAlive?"CHẠY 24/7":"THEO YÊU CẦU"),9,keepAlive?MINT:MUTED,true,1);addText(titles,"MẠNG RIÊNG: "+networkMode,9,BLUE,true,0);
        head.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        TextView more=txt("⋮",23,MUTED,true);more.setGravity(Gravity.CENTER);more.setOnClickListener(v->deviceMenu(index));head.addView(more,lp(28,34));outer.addView(head);gap(outer,11);
        LinearLayout screen=row();screen.setGravity(Gravity.CENTER);screen.setPadding(dp(12),dp(13),dp(12),dp(13));screen.setBackground(gradient(0xFFF0F3FF,0xFFE8F4F3,14));
        screen.setOnClickListener(v->openDevice(index));
        LinearLayout phone=col();phone.setGravity(Gravity.CENTER);phone.setPadding(dp(10),dp(8),dp(10),dp(8));phone.setBackground(shape(0xFF26354B,16,0));
        LinearLayout display=col();display.setGravity(Gravity.CENTER);display.setPadding(dp(8),dp(9),dp(8),dp(9));display.setBackground(gradient(0xFFFDFEFF,0xFFE4EAF8,10));
        addText(display,"TIDEUS CLOUD",8,0xFF53627B,true,4);
        TextView android=txt("ANDROID",13,0xFF2C4267,true);android.setGravity(Gravity.CENTER);display.addView(android);gap(display,5);
        LinearLayout icons=row();for(String s:new String[]{"◎","▶","⚙"}){TextView ic=txt(s,12,BLUE,true);ic.setGravity(Gravity.CENTER);ic.setBackground(shape(WHITE,7,0));LinearLayout.LayoutParams ip=lp(26,25);ip.setMargins(dp(2),0,dp(2),0);icons.addView(ic,ip);}display.addView(icons);
        phone.addView(display,lp(104,78));screen.addView(phone,lp(124,100));
        LinearLayout info=col();info.setPadding(dp(12),0,0,0);info.addView(pill("CHỜ CLOUD HOST",0xFF97611D,0xFFFFF2DD));gap(info,6);
        addText(info,"Chưa khởi chạy",12,INK,true,3);addText(info,"Cấu hình đã lưu",10,MUTED,false,0);
        screen.addView(info,new LinearLayout.LayoutParams(0,-2,1));outer.addView(screen);gap(outer,10);
        LinearLayout buttons=row();
        TextView open=btn("Mở máy",true);open.setOnClickListener(v->openDevice(index));
        TextView restart=btn("Khởi động",false);restart.setOnClickListener(v->cloudRequired());
        buttons.addView(open,new LinearLayout.LayoutParams(0,dp(41),1));
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,dp(41),1);rp.leftMargin=dp(7);buttons.addView(restart,rp);
        outer.addView(buttons);
        return outer;
    }
    private void deviceMenu(int i){
        new AlertDialog.Builder(this).setTitle(getDevice(i).optString("name"))
            .setItems(new String[]{"Mở thông tin","Đổi tên","Tạo bản sao cấu hình","Xóa cấu hình"},(d,w)->{
                if(w==0)openDevice(i);else if(w==1)renameDevice(i);else if(w==2)duplicateDevice(i);else if(w==3)deleteDevice(i);
            }).show();
    }
    private void renameDevice(int i){
        EditText e=new EditText(this);e.setText(getDevice(i).optString("name"));e.setSingleLine(true);
        new AlertDialog.Builder(this).setTitle("Đổi tên cloud phone").setView(e).setNegativeButton("Hủy",null).setPositiveButton("Lưu",(d,w)->{
            String n=e.getText().toString().trim();if(n.isEmpty())return;
            try{getDevice(i).put("name",n);persist();show("devices");}catch(Exception ignored){}
        }).show();
    }
    private void duplicateDevice(int i){
        try{JSONObject cp=new JSONObject(getDevice(i).toString());cp.put("name",cp.optString("name")+" Copy");cp.put("id",UUID.randomUUID().toString());devices.put(cp);persist();show("devices");}
        catch(Exception ignored){}
    }
    private void deleteDevice(int i){
        new AlertDialog.Builder(this).setTitle("Xóa cấu hình?").setMessage("Chỉ xóa bản cấu hình cục bộ. Không có máy cloud nào bị xóa vì chưa kết nối Cloud Host.")
            .setNegativeButton("Giữ lại",null).setPositiveButton("Xóa",(d,w)->{JSONArray n=new JSONArray();for(int x=0;x<devices.length();x++)if(x!=i)n.put(devices.opt(x));devices=n;persist();show("devices");}).show();
    }
    private void openDevice(int i){
        JSONObject o=getDevice(i);if(o==null)return;
        prefs.edit().putInt("active_device",i).apply();show("viewer");
    }
    private void groupAction(){
        if(selected.isEmpty()){toast("Chọn ít nhất một máy.");return;}
        new AlertDialog.Builder(this).setTitle("Điều khiển nhóm")
            .setMessage("Đã chọn "+selected.size()+" cấu hình. Khi backend hỗ trợ nhóm, bạn có thể mở đồng thời hoặc gửi thao tác đồng bộ. Hiện chưa có Cloud Host nên không gửi lệnh chạy.")
            .setPositiveButton("Đã hiểu",null).show();
    }
    private void createPage(){
        heading("ADD CLOUD PHONE","Tạo nhiều máy độc lập","Mỗi cloud phone có hệ điều hành, CPU, RAM, ổ đĩa và chế độ chạy riêng.");
        LinearLayout form=card();
        addText(form,"TÊN MÁY / TIỀN TỐ",10,MUTED,true,6);
        EditText name=field("Ví dụ: Tideus Phone","Tideus Phone");
        form.addView(name,lp(-1,46));gap(form,12);

        addText(form,"SỐ MÁY MUỐN TẠO",10,MUTED,true,6);
        LinearLayout qty=row();
        TextView minus=btn("−",false),plus=btn("+",false),count=txt("1 máy",16,BLUE,true);
        count.setGravity(Gravity.CENTER);
        final int[] amount={1};
        minus.setOnClickListener(v->{amount[0]=Math.max(1,amount[0]-1);count.setText(amount[0]+" máy");});
        plus.setOnClickListener(v->{amount[0]=Math.min(20,amount[0]+1);count.setText(amount[0]+" máy");});
        qty.addView(minus,lp(48,42));
        qty.addView(count,new LinearLayout.LayoutParams(0,-2,1));
        qty.addView(plus,lp(48,42));
        form.addView(qty);gap(form,12);

        addText(form,"ANDROID VERSION",10,MUTED,true,6);
        Spinner os=spinner(new String[]{"Android 16","Android 15","Android 14","Android 13","Theo Cloud Host"});
        form.addView(os,lp(-1,46));gap(form,12);

        addText(form,"CPU CHO MỖI MÁY",10,MUTED,true,5);
        Spinner cpu=spinner(new String[]{"2 Core","4 Core","6 Core","8 Core"});
        form.addView(cpu,lp(-1,46));gap(form,12);

        addText(form,"RAM RIÊNG / MÁY",10,MUTED,true,4);
        TextView ramValue=txt("6 GB",14,BLUE,true);form.addView(ramValue);
        SeekBar ram=seekBar(30,4);
        ram.setProgress(4);
        ram.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean user){ramValue.setText((p+2)+" GB");}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        form.addView(ram,lp(-1,38));
        addText(form,"Chọn từ 2 GB đến 32 GB RAM cho từng VM.",10,MUTED,false,12);

        addText(form,"Ổ ĐĨA CLOUD RIÊNG / MÁY",10,MUTED,true,4);
        TextView diskValue=txt("64 GB",14,BLUE,true);form.addView(diskValue);
        SeekBar disk=seekBar(62,6);
        disk.setProgress(6);
        disk.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean user){diskValue.setText((16+p*8)+" GB");}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        form.addView(disk,lp(-1,38));
        addText(form,"Chọn từ 16 GB đến 512 GB cho từng ổ đĩa VM.",10,MUTED,false,12);

        addText(form,"MẠNG RIÊNG CỦA MỖI MÁY",10,MUTED,true,6);
        Spinner network=spinner(new String[]{"Tự động theo Cloud Host","5 Mbps","10 Mbps","25 Mbps","50 Mbps","100 Mbps","Không giới hạn"});
        form.addView(network,lp(-1,46));gap(form,6);
        addText(form,"Mỗi VM có card mạng ảo và cấu hình băng thông/QoS riêng. Băng thông thực tế còn tùy uplink của Cloud Host.",10,MUTED,false,12);

        CheckBox keepAlive=new CheckBox(this);
        keepAlive.setText("Duy trì máy chạy 24/7");
        keepAlive.setTextColor(INK);keepAlive.setTextSize(14);
        keepAlive.setButtonTintList(android.content.res.ColorStateList.valueOf(BLUE));
        keepAlive.setChecked(true);
        form.addView(keepAlive,lp(-1,48));
        addText(form,"Cài đặt này được lưu riêng cho từng máy. Cloud Host phải luôn sẵn sàng để đảm bảo chạy liên tục.",10,MUTED,false,0);
        content.addView(form);gap(content,12);

        notice(content,"MÁY CHẠY ĐỘC LẬP",
            "Mỗi VM sẽ có ID, RAM, CPU, ổ đĩa, dữ liệu và trạng thái riêng. Khởi động, dừng, khởi động lại hoặc xóa một máy không ảnh hưởng máy còn lại. Mức RAM/ổ đĩa ở đây là cho MỖI máy.");
        gap(content,8);
        notice(content,"LƯU Ý 24/7",
            "Chạy liên tục cần Cloud Host có đủ tài nguyên hoạt động 24/24. Tổng tài nguyên cần thiết tăng theo số máy chạy cùng lúc và máy chủ/lưu trữ/băng thông có thể tính phí.");
        gap(content,12);

        TextView save=btn("＋  Lưu "+amount[0]+" cấu hình độc lập",true);
        final TextView saveButton=save;
        minus.setOnClickListener(v->{amount[0]=Math.max(1,amount[0]-1);count.setText(amount[0]+" máy");saveButton.setText("＋  Lưu "+amount[0]+" cấu hình độc lập");});
        plus.setOnClickListener(v->{amount[0]=Math.min(20,amount[0]+1);count.setText(amount[0]+" máy");saveButton.setText("＋  Lưu "+amount[0]+" cấu hình độc lập");});
        save.setOnClickListener(v->{
            String base=name.getText().toString().trim();
            if(base.isEmpty()){toast("Nhập tên hoặc tiền tố máy.");return;}
            int cores=new int[]{2,4,6,8}[cpu.getSelectedItemPosition()];
            int ramGb=ram.getProgress()+2;
            int diskGb=16+disk.getProgress()*8;
            int total=amount[0];
            String version=os.getSelectedItem().toString();
            int[] limits={0,5,10,25,50,100,-1};
            int netMbps=limits[network.getSelectedItemPosition()];
            String netMode=network.getSelectedItem().toString();
            for(int x=1;x<=total;x++){
                JSONObject device=new JSONObject();
                try{
                    String deviceName=total==1?base:base+" "+String.format(Locale.ROOT,"%02d",x);
                    device.put("id",UUID.randomUUID().toString());
                    device.put("name",deviceName);
                    device.put("os",version);
                    device.put("cpu",cores);
                    device.put("ram",ramGb);
                    device.put("disk",diskGb);
                    device.put("always_on",keepAlive.isChecked());
                    device.put("network_mbps",netMbps);
                    device.put("network_mode",netMode);
                    device.put("virtual_nic",true);
                    device.put("created",System.currentTimeMillis());
                    device.put("cloud_status","draft");
                    device.put("isolated",true);
                    devices.put(device);
                }catch(Exception ignored){}
            }
            persist();
            toast("Đã lưu "+total+" cấu hình máy độc lập.");
            show("devices");
        });
        content.addView(save,lp(-1,50));
        footer();
    }
    private SeekBar seekBar(int max,int initial){
        SeekBar s=new SeekBar(this);
        s.setMax(max);s.setProgress(initial);
        s.setProgressTintList(android.content.res.ColorStateList.valueOf(BLUE));
        s.setThumbTintList(android.content.res.ColorStateList.valueOf(BLUE));
        return s;
    }
    private void footer(){
        gap(content,14);
        addText(content,"TIDEUS VM BOX  •  CLOUD PHONE MANAGER  •  UI 0.3.0",9,MUTED,false,5);
    }
    private EditText field(String hint,String value){EditText e=new EditText(this);e.setSingleLine(true);e.setTextSize(14);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setHint(hint);e.setText(value);e.setPadding(dp(12),0,dp(12),0);e.setBackground(shape(0xFFF8FAFD,12,LINE));return e;}
    private Spinner spinner(String[] entries){Spinner s=new Spinner(this);ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,entries);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setBackground(shape(0xFFF8FAFD,12,LINE));return s;}
    private void viewerPage(){
        final int activeIndex=prefs.getInt("active_device",0);
        final JSONObject vm=getDevice(activeIndex);
        if(vm==null){
            heading("REMOTE SCREEN","Chưa chọn máy","Hãy chọn một cloud phone từ danh sách.");
            TextView back=btn("Về danh sách",true);back.setOnClickListener(v->show("devices"));content.addView(back);
            return;
        }
        final String vmId=vm.optString("id","vm-"+activeIndex);
        final String title=vm.optString("name","Cloud Phone");
        final String qualityKey="quality_"+vmId;
        final String modeKey="control_mode_"+vmId;
        final String quality=prefs.getString(qualityKey,"Auto");
        final boolean proMode=prefs.getBoolean(modeKey,true);

        LinearLayout top=row();
        top.addView(txt("CLOUD PHONE  /  REMOTE",10,BLUE,true),new LinearLayout.LayoutParams(0,-2,1));
        top.addView(pill("● CHỜ CLOUD",0xFF9A681F,0xFFFFF1D8));
        content.addView(top);gap(content,6);
        addText(content,title,23,INK,true,3);
        addText(content,"ID: "+vmId.substring(0,Math.min(8,vmId.length()))+"  •  "+vm.optString("os","Android"),10,MUTED,false,10);

        LinearLayout preview=col();
        preview.setGravity(Gravity.CENTER);
        preview.setPadding(dp(14),dp(16),dp(14),dp(16));
        preview.setBackground(gradient(0xFF18243B,0xFF253A5A,22));
        LinearLayout phone=col();
        phone.setGravity(Gravity.CENTER);
        phone.setPadding(dp(8),dp(9),dp(8),dp(9));
        phone.setBackground(shape(0xFF0E1728,22,0));
        LinearLayout display=col();
        display.setGravity(Gravity.CENTER);
        display.setPadding(dp(15),dp(28),dp(15),dp(28));
        display.setBackground(gradient(0xFFEEF3FF,0xFFE4ECF8,15));
        TextView android=txt("ANDROID CLOUD",11,0xFF40577B,true);android.setGravity(Gravity.CENTER);display.addView(android);
        gap(display,18);
        TextView cloud=txt("☁",38,BLUE,true);cloud.setGravity(Gravity.CENTER);display.addView(cloud);
        gap(display,8);
        addText(display,"ĐANG CHỜ KẾT NỐI",12,INK,true,5);
        addText(display,"Màn hình Android thật sẽ xuất hiện tại đây khi Cloud Host cấp phiên stream.",10,MUTED,false,0);
        phone.addView(display,lp(230,290));
        preview.addView(phone,lp(246,-2));
        gap(preview,10);
        addText(preview,"PREVIEW  •  "+quality+"  •  "+(proMode?"PRO CONTROL":"SIMPLE CONTROL"),9,0xFFC6D5F2,true,0);
        content.addView(preview,lp(-1,-2));gap(content,12);

        LinearLayout metrics=card();
        LinearLayout metricRow=row();
        metricRow.addView(metric("PING","—","ms"),new LinearLayout.LayoutParams(0,-2,1));
        metricRow.addView(metric("STREAM FPS","—","FPS"),new LinearLayout.LayoutParams(0,-2,1));
        metricRow.addView(metric("BITRATE","Auto","Mbps"),new LinearLayout.LayoutParams(0,-2,1));
        metrics.addView(metricRow);
        gap(metrics,9);
        addText(metrics,"Mạng điều khiển: "+clientNetworkSummary(),10,BLUE,true,2);
        addText(metrics,"Mạng Internet của VM: "+vm.optString("network_mode","Tự động theo Cloud Host"),10,MUTED,false,0);
        content.addView(metrics);gap(content,12);

        LinearLayout actions=card();
        addText(actions,"THAO TÁC NHANH",11,INK,true,9);
        LinearLayout first=row();
        first.addView(tool("⌂","Home",()->remoteAction("Home")),new LinearLayout.LayoutParams(0,dp(66),1));
        first.addView(tool("‹","Back",()->remoteAction("Back")),new LinearLayout.LayoutParams(0,dp(66),1));
        first.addView(tool("▢","Recent",()->remoteAction("Recent apps")),new LinearLayout.LayoutParams(0,dp(66),1));
        first.addView(tool("⟳","Rotate",()->remoteAction("Rotate")),new LinearLayout.LayoutParams(0,dp(66),1));
        actions.addView(first);gap(actions,8);
        LinearLayout second=row();
        second.addView(tool("⌨","Keyboard",()->remoteAction("Keyboard")),new LinearLayout.LayoutParams(0,dp(66),1));
        second.addView(tool("▧","Screenshot",()->remoteAction("Screenshot")),new LinearLayout.LayoutParams(0,dp(66),1));
        second.addView(tool("▤","Clipboard",()->remoteAction("Clipboard")),new LinearLayout.LayoutParams(0,dp(66),1));
        second.addView(tool("⇧","Upload",()->remoteAction("Upload file")),new LinearLayout.LayoutParams(0,dp(66),1));
        actions.addView(second);gap(actions,8);
        LinearLayout third=row();
        third.addView(tool("⛶","Fullscreen",()->remoteAction("Fullscreen")),new LinearLayout.LayoutParams(0,dp(66),1));
        third.addView(tool("↻","Reconnect",()->remoteAction("Reconnect stream")),new LinearLayout.LayoutParams(0,dp(66),1));
        third.addView(tool("⚙","VM settings",()->editVmSettings(activeIndex)),new LinearLayout.LayoutParams(0,dp(66),1));
        third.addView(tool("⋯","More",()->showRemoteMenu(activeIndex)),new LinearLayout.LayoutParams(0,dp(66),1));
        actions.addView(third);
        content.addView(actions);gap(content,12);

        LinearLayout preferences=card();
        addText(preferences,"ĐIỀU CHỈNH KẾT NỐI",11,INK,true,8);
        LinearLayout qualityRow=row();
        LinearLayout qText=col();
        addText(qText,"Chất lượng truyền màn hình",13,INK,true,2);
        addText(qText,"Tự động theo đường truyền điện thoại",10,MUTED,false,0);
        qualityRow.addView(qText,new LinearLayout.LayoutParams(0,-2,1));
        TextView qualityButton=btn(quality+"  ▾",true);
        qualityButton.setOnClickListener(v->chooseQuality(vmId));
        qualityRow.addView(qualityButton,lp(112,42));preferences.addView(qualityRow);gap(preferences,10);
        LinearLayout modeRow=row();
        LinearLayout mText=col();addText(mText,"Chế độ điều khiển",13,INK,true,2);addText(mText,"Simple hoặc Professional toolbar",10,MUTED,false,0);
        modeRow.addView(mText,new LinearLayout.LayoutParams(0,-2,1));
        TextView mode=btn(proMode?"Professional":"Simple",false);
        mode.setOnClickListener(v->{prefs.edit().putBoolean(modeKey,!prefs.getBoolean(modeKey,true)).apply();viewerPage();});
        modeRow.addView(mode,lp(122,42));preferences.addView(modeRow);
        content.addView(preferences);gap(content,12);

        TextView back=btn("←  Danh sách Cloud Phone",false);
        back.setOnClickListener(v->show("devices"));content.addView(back,lp(-1,46));
        notice(content,"ĐỘ MƯỢT PHỤ THUỘC HAI ĐƯỜNG MẠNG",
            "Mạng Internet riêng của VM ảnh hưởng tải ứng dụng và hoạt động bên trong Android. Mạng điện thoại của bạn cùng độ trễ tới Cloud Host ảnh hưởng độ mượt khi xem và điều khiển từ xa. CPU/GPU của host và bộ mã hóa cũng ảnh hưởng FPS.");
        footer();
    }
    private LinearLayout metric(String label,String value,String unit){
        LinearLayout c=col();c.setGravity(Gravity.CENTER);
        addText(c,label,8,MUTED,true,3);
        TextView v=txt(value,17,INK,true);v.setGravity(Gravity.CENTER);c.addView(v);
        TextView u=txt(unit,8,MUTED,false);u.setGravity(Gravity.CENTER);c.addView(u);
        return c;
    }
    private LinearLayout tool(String symbol,String label,Runnable action){
        LinearLayout box=col();box.setGravity(Gravity.CENTER);
        box.setPadding(dp(3),dp(7),dp(3),dp(5));box.setBackground(shape(0xFFF3F6FB,12,0));
        TextView icon=txt(symbol,20,BLUE,true);icon.setGravity(Gravity.CENTER);box.addView(icon);
        TextView text=txt(label,9,INK,true);text.setGravity(Gravity.CENTER);box.addView(text);
        box.setOnClickListener(v->action.run());
        return box;
    }
    private String clientNetworkSummary(){
        try{
            android.net.ConnectivityManager cm=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
            if(cm==null)return "Không xác định";
            android.net.Network network=cm.getActiveNetwork();
            android.net.NetworkCapabilities caps=cm.getNetworkCapabilities(network);
            if(caps==null)return "Mất kết nối";
            String type=caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)?"4G/5G":
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)?"Ethernet":"Internet";
            int mbps=caps.getLinkDownstreamBandwidthKbps()/1000;
            return type+(mbps>0?"  •  ước tính "+mbps+" Mbps":"");
        }catch(Exception e){return "Không xác định";}
    }
    private void chooseQuality(String vmId){
        String[] values={"Auto","240p","360p","480p","720p","1080p"};
        String key="quality_"+vmId;
        String current=prefs.getString(key,"Auto");
        int selected=0;for(int i=0;i<values.length;i++)if(values[i].equals(current))selected=i;
        new AlertDialog.Builder(this).setTitle("Chất lượng stream")
            .setSingleChoiceItems(values,selected,(d,w)->{prefs.edit().putString(key,values[w]).apply();d.dismiss();viewerPage();})
            .setNegativeButton("Đóng",null).show();
    }
    private void remoteAction(String action){
        new AlertDialog.Builder(this).setTitle(action)
            .setMessage("Chưa có Cloud Host/remote-control channel nên lệnh chưa được gửi tới Android VM. Nút điều khiển sẽ hoạt động thật sau khi kết nối backend.")
            .setPositiveButton("Đã hiểu",null).show();
    }
    private void showRemoteMenu(int index){
        new AlertDialog.Builder(this).setTitle("Công cụ Cloud Phone")
            .setItems(new String[]{"Khởi động lại máy","Tắt máy","Chỉnh mạng VM","Cấu hình RAM và ổ đĩa","Chế độ điều khiển","Thoát điều khiển"},(d,w)->{
                if(w==0)remoteAction("Khởi động lại");
                else if(w==1)remoteAction("Tắt máy");
                else if(w==2)editVmSettings(index);
                else if(w==3)editVmSettings(index);
                else if(w==4){String id=getDevice(index).optString("id","");String k="control_mode_"+id;prefs.edit().putBoolean(k,!prefs.getBoolean(k,true)).apply();viewerPage();}
                else show("devices");
            }).show();
    }
    private void editVmSettings(int index){
        JSONObject vm=getDevice(index);if(vm==null)return;
        String[] options={"Đổi tên máy","Cài đặt mạng riêng","Duy trì chạy 24/7","Xem thông số máy"};
        new AlertDialog.Builder(this).setTitle(vm.optString("name"))
            .setItems(options,(d,w)->{
                if(w==0)renameDevice(index);
                else if(w==1)editVmNetwork(index);
                else if(w==2){
                    try{vm.put("always_on",!vm.optBoolean("always_on",false));persist();viewerPage();}
                    catch(Exception ignored){}
                }else{
                    new AlertDialog.Builder(this).setTitle("Thông số VM")
                        .setMessage("CPU: "+vm.optInt("cpu",4)+" Core\nRAM: "+vm.optInt("ram",6)+" GB\nỔ đĩa cloud: "+vm.optInt("disk",32)+" GB\nMạng VM: "+vm.optString("network_mode","Tự động")+"\nChạy 24/7: "+(vm.optBoolean("always_on",false)?"Bật":"Tắt"))
                        .setPositiveButton("OK",null).show();
                }
            }).show();
    }
    private void editVmNetwork(int index){
        JSONObject vm=getDevice(index);if(vm==null)return;
        String[] options={"Tự động theo Cloud Host","5 Mbps","10 Mbps","25 Mbps","50 Mbps","100 Mbps","Không giới hạn"};
        int[] limits={0,5,10,25,50,100,-1};
        String current=vm.optString("network_mode",options[0]);int selected=0;
        for(int i=0;i<options.length;i++)if(options[i].equals(current))selected=i;
        new AlertDialog.Builder(this).setTitle("Mạng riêng của VM")
            .setSingleChoiceItems(options,selected,(d,w)->{
                try{vm.put("network_mode",options[w]);vm.put("network_mbps",limits[w]);persist();d.dismiss();viewerPage();}
                catch(Exception ignored){}
            }).setNegativeButton("Hủy",null).show();
    }
    private void cloudPage(){
        heading("CLOUD DATA","Cloud & lưu trữ","Quản lý máy chủ, ổ đĩa VM và phiên làm việc.");
        LinearLayout s=card();s.addView(pill("● CHƯA KẾT NỐI",0xFF98641F,0xFFFFF1D8));gap(s,9);
        addText(s,"Cloud Host chưa được cấu hình",17,INK,true,5);
        addText(s,"Chưa có máy chủ để cấp phát Android VM. Dữ liệu cấu hình hiện được lưu nhẹ trong ứng dụng.",12,MUTED,false,12);
        TextView settings=btn("Thiết lập máy chủ",true);settings.setOnClickListener(v->show("profile"));s.addView(settings);content.addView(s);gap(content,12);
        LinearLayout data=card();addText(data,"REMOTE STORAGE",10,MUTED,true,7);addText(data,"Chưa có ổ đĩa cloud",17,INK,true,5);
        addText(data,"Mỗi máy sẽ có ổ đĩa riêng trên Cloud Storage. Ứng dụng không tải toàn bộ ổ đĩa về điện thoại.",12,MUTED,false,0);content.addView(data);
        notice(content,"BĂNG THÔNG VẪN ĐƯỢC TÍNH","Dữ liệu máy ảo nằm trên cloud nhưng stream màn hình vẫn tiêu thụ Wi‑Fi/4G/5G. Máy chủ, ổ đĩa và băng thông cloud cũng có thể tính phí.");
        footer();
    }
    private void profilePage(){
        heading("SETTINGS","Tài khoản & cài đặt","Cấu hình địa chỉ backend khi hệ thống cloud đã sẵn sàng.");
        LinearLayout c=card();addText(c,"CLOUD API URL",10,MUTED,true,6);
        EditText url=field("https://api.example.com",prefs.getString("api_url",""));c.addView(url,lp(-1,46));gap(c,9);
        TextView save=btn("Lưu địa chỉ",true);save.setOnClickListener(v->{
            String u=url.getText().toString().trim();
            if(!u.isEmpty()&&!u.startsWith("https://")){toast("Hãy dùng HTTPS.");return;}
            prefs.edit().putString("api_url",u).apply();toast("Đã lưu địa chỉ. Chưa kiểm tra backend.");
        });c.addView(save);addText(c,"Trạng thái: Chưa xác thực",11,ORANGE,false,0);content.addView(c);gap(content,12);
        LinearLayout sec=card();addText(sec,"BẢO MẬT & RIÊNG TƯ",12,INK,true,6);
        addText(sec,"• Token phiên ngắn hạn\n• Phân quyền riêng từng tài khoản\n• Không mở ADB công khai\n• Xác nhận trước khi xóa VM\n• Hạn mức CPU, RAM, dung lượng và chi phí",12,MUTED,false,0);content.addView(sec);
        footer();
    }
    private void notice(LinearLayout p,String title,String body){
        LinearLayout c=col();c.setPadding(dp(14),dp(13),dp(14),dp(13));c.setBackground(shape(0xFFFFF7E8,14,0));
        addText(c,title,11,0xFF99671F,true,5);addText(c,body,11,0xFF806E52,false,0);p.addView(c,lp(-1,-2));
    }
    private void cloudRequired(){
        new AlertDialog.Builder(this).setTitle("Cloud Host chưa kết nối")
            .setMessage("Chức năng này cần Cloud API và máy chủ chạy Android VM. Cấu hình hiện được lưu trên ứng dụng; chưa có lệnh chạy thật nào được gửi.")
            .setPositiveButton("Đã hiểu",null).show();
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
}
