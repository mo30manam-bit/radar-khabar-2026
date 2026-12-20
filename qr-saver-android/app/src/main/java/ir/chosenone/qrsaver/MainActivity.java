package ir.chosenone.qrsaver;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.database.*;
import android.database.sqlite.*;
import android.graphics.*;
import android.animation.ValueAnimator;
import android.net.Uri;
import android.net.wifi.p2p.WifiP2pManager;
import android.net.wifi.p2p.WifiP2pDevice;
import android.net.wifi.p2p.WifiP2pDeviceList;
import android.net.wifi.p2p.WifiP2pConfig;
import android.net.wifi.p2p.WifiP2pInfo;
import android.net.NetworkInfo;
import java.net.Socket;
import java.net.ServerSocket;
import java.net.InetSocketAddress;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import android.text.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfDocument;
import android.text.TextPaint;
import android.text.Layout;
import android.text.TextDirectionHeuristics;
import java.io.*;
import java.util.*;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.EncodeHintType;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import androidx.fragment.app.FragmentActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import android.provider.MediaStore;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;

// QC Man 2.12 - QR card frame sizing fix.
// QC Man 2.22 - selectable folder exports to PDF and XLSX.
// QC Man 2.13 - compact archive action rows.
public class MainActivity extends FragmentActivity {
    DB db; LinearLayout list; EditText search; Typeface uiFont,uiBold; TextView backupStatusView; Handler backupHandler=new Handler(Looper.getMainLooper()); Runnable backupRunnable; boolean backupRunning=false; long replaceId=-1,pendingRecordId=-1; String pendingRecordName="",pendingRecordDescription="",pendingRecordFormat=""; long pendingBankTemplateId=-1; Button bubbleToggleButton; HashSet<Long> selectedIds=new HashSet<>(); String pendingTemplate=""; String currentFolder=""; boolean pendingFolderScan=false; String pendingFolderScanTarget=""; boolean pendingDesktopPairScan=false; long pendingImageId=-1; long updateDownloadId=-1; BroadcastReceiver updateReceiver; boolean updateVerificationRunning=false; String pendingFolderExportFile=""; String bankTemplateQuery="";
    int bg=0xff0b1220, panel=0xff15243a, panel2=0xff1b304c, ink=0xfff1f7ff, muted=0xff9bb0c9, blue=0xff42c8ff, cyan=0xff16e0c2, hero1=0xff123b50, hero2=0xff15304b, hero3=0xff20294a, outline=0xff35516d, heroMuted=0xffc4d9e8, accentSoft=0xff8fe9e0; PopupWindow menuPopup; AlertDialog lockDialog; boolean appUnlocked=false;
    static final int CAMERA_REQ=77;
    static final int WIFI_DIRECT_PERMISSION_REQ=79;
    static final int WIFI_DIRECT_PORT=48762;
    WifiP2pManager wifiP2pManager; WifiP2pManager.Channel wifiP2pChannel; BroadcastReceiver wifiP2pReceiver; boolean wifiReceiverRegistered=false; boolean wifiTransferStarted=false; String pendingWifiMode=""; AlertDialog wifiPeerDialog; ProgressDialog wifiSearchProgress; ArrayList<WifiP2pDevice> wifiPeers=new ArrayList<>();

    @Override public void onCreate(Bundle b) { super.onCreate(b); applyAppearance(); getWindow().setStatusBarColor(bg); getWindow().setNavigationBarColor(bg); db=new DB(this); db.ensureBankDefaults(); removeLegacyRootBankFolder(); try{uiFont=Typeface.createFromAsset(getAssets(),"Vazirmatn.ttf");uiBold=Typeface.create(uiFont,Typeface.BOLD);}catch(Exception ignored){uiFont=Typeface.create("sans-serif",Typeface.NORMAL);uiBold=Typeface.create("sans-serif-medium",Typeface.BOLD);} build(); }
    void applyAppearance(){boolean light=getSharedPreferences("qrsaver",MODE_PRIVATE).getBoolean("theme_light",false);if(light){bg=0xfff3f6fa;panel=0xffffffff;panel2=0xffe4edf6;ink=0xff172536;muted=0xff52677e;blue=0xff1769aa;cyan=0xff087f78;hero1=0xffdcecf5;hero2=0xffe8eef8;hero3=0xffdfe8f4;heroMuted=0xff425b70;accentSoft=0xff1769aa;outline=0xffa9bdcf;}else{bg=0xff080f1b;panel=0xff14243a;panel2=0xff1d3550;ink=0xfff4f8ff;muted=0xffb3c2d4;blue=0xff55c8ff;cyan=0xff21e6c5;hero1=0xff123b50;hero2=0xff15304b;hero3=0xff20294a;heroMuted=0xffc4d9e8;accentSoft=0xff8fe9e0;outline=0xff35516d;}if(getWindow()!=null){getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);getWindow().getDecorView().setBackgroundColor(bg);getWindow().getDecorView().setSystemUiVisibility(light?(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR):0);}}
    String tr(String s){String lang=getSharedPreferences("qrsaver",MODE_PRIVATE).getString("language","fa");if("fa".equals(lang))return s;if("ar".equals(lang)){String[][] ar={{"QC BANK","QC الخاص بي"},{"پروفایل","الملف الشخصي"},{"آرشیو کدهای من","أرشيف الرموز"},{"تنظیمات","الإعدادات"},{"امنیت","الأمان"},{"ظاهر برنامه","المظهر"},{"زبان برنامه","لغة التطبيق"},{"روشن","فاتح"},{"تاریک","داكن"},{"فارسی","الفارسية"},{"انگلیسی","الإنجليزية"},{"عربی","العربية"},{"اثر انگشت","بصمة الإصبع"},{"رمز عبور","كلمة المرور"},{"الگوی ترسیمی","نمط القفل"},{"بستن","إغلاق"},{"انصراف","إلغاء"},{"تأیید نهایی","تأكيد"}};for(String[] p:ar)if(s.equals(p[0]))return p[1];}String[][] pairs={
      {"QC BANK","My QC"},{"آرشیو هوشمند کدهای QR","Smart QR Code Archive"},{"اسکن سریع و مدیریت آسان","Quick Scan & Easy Management"},{"همه کدها،\nیک‌جا و همیشه در دسترس","All your codes,\none place, always available"},{"ذخیره، دسته‌بندی و بازیابی QRها فقط روی گوشی شما","Save, organize and restore QR codes on your phone"},{"شروع سریع","Quick Start"},{"⌗     اسکن QR و بارکد با دوربین","⌗     Scan QR & Barcode"},{"▧  انتخاب از تصویر","▧  Scan Image"},{"＋  ساخت QR یا بارکد","＋  Create QR / Barcode"},{"✎  افزودن با نام و توضیحات دلخواه","✎  Add Name & Description"},{"▣  ورود پوشه","▣  Import Folder"},{"▤  پوشه جدید","▤  New Folder"},{"ابزارهای آرشیو","Archive Tools"},{"به‌روزرسانی","Update"},{"ژورنال","History"},{"قالب‌ها","Templates"},{"پروفایل","Profile"},{"اشتراک‌گذاری برنامه","Share App"},{"اشتراک‌گذاری آرشیو","Share Archive"},{"پشتیبان‌گیری الآن","Back Up Now"},{"بازیابی نسخه پشتیبان","Restore Backup"},{"ذخیره بک‌آپ در حافظه گوشی","Save Backup to Phone"},{"آرشیو کدهای من","My Code Archive"},{"مدیریت و جست‌وجو","Manage & Search"},{"⌕   جست‌وجو در نام، محتوا یا پوشه","⌕   Search name, content or folder"},{"🔒  اطلاعات شما فقط روی همین گوشی نگهداری می‌شود","🔒  Your data stays on this device"},{"منو","Menu"},{"تنظیمات","Settings"},{"ظاهر برنامه","Appearance"},{"روشن","Light"},{"تاریک","Dark"},{"زبان برنامه","App Language"},{"فارسی","Persian"},{"انگلیسی","English"},{"عربی","Arabic"},{"امنیت","Security"},{"رمز عبور","Password"},{"الگوی ترسیمی","Pattern Lock"},{"اثر انگشت","Fingerprint"},{"ذخیره شد","Saved"},{"بازگشت","Back"},{"بستن","Close"},{"تأیید نهایی","Confirm"},{"انصراف","Cancel"}
    };for(String[] p:pairs)if(s.equals(p[0]))return p[1];return s;}
    GradientDrawable rounded(int color,int r){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(r);return d;}
    GradientDrawable outlined(int fill,int stroke,int r){GradientDrawable d=rounded(fill,r);d.setStroke(2,stroke);return d;}
    TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(tr(s));t.setTextSize(size);t.setTextColor(color);boolean rtl="fa".equals(getSharedPreferences("qrsaver",MODE_PRIVATE).getString("language","fa"))||"ar".equals(getSharedPreferences("qrsaver",MODE_PRIVATE).getString("language","fa"));t.setGravity(rtl?Gravity.RIGHT:Gravity.LEFT);t.setTextDirection(rtl?View.TEXT_DIRECTION_RTL:View.TEXT_DIRECTION_LTR);t.setTypeface(uiFont!=null?uiFont:Typeface.create("sans-serif",Typeface.NORMAL));t.setIncludeFontPadding(false);return t;}
    Button btn(String s, boolean primary){Button b=new Button(this);b.setText(tr(s));b.setTextColor(primary?0xff061925:ink);b.setTextSize(13);b.setAllCaps(false);b.setTypeface(uiBold!=null?uiBold:Typeface.create("sans-serif-medium",Typeface.BOLD));b.setPadding(12,8,12,8);b.setMinHeight(0);b.setStateListAnimator(null);b.setBackground(rounded(primary?cyan:panel2,18));return b;}
    void build(){
        ScrollView root=new ScrollView(this);
        root.setFillViewport(true);
        root.setBackgroundColor(bg);
        root.setClipToPadding(false);
        ViewCompat.setOnApplyWindowInsetsListener(root,(view,insets)->{androidx.core.graphics.Insets bars=insets.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());view.setPadding(0,bars.top,0,bars.bottom);return insets;});
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(1);
        page.setPadding(18,18,18,28);
        root.addView(page);

        LinearLayout top=new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(2,2,2,14);
        LinearLayout brand=new LinearLayout(this);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo=label("QC",17,0xff071521);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(rounded(cyan,16));
        logo.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
        brand.addView(logo,new LinearLayout.LayoutParams(46,46));
        LinearLayout brandText=new LinearLayout(this);
        brandText.setOrientation(1);
        brandText.setPadding(11,0,0,0);
        TextView appName=label("QC BANK",20,ink);
        appName.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
        brandText.addView(appName);
        TextView tagline=label("آرشیو هوشمند کدهای QR",11,muted);
        brandText.addView(tagline);
        top.addView(brandText);
        View gap=new View(this);
        top.addView(gap,new LinearLayout.LayoutParams(0,1,1));
        HeaderGlyph calendar=new HeaderGlyph(this,false);LinearLayout.LayoutParams calendarLp=new LinearLayout.LayoutParams(dp(46),dp(46));calendarLp.rightMargin=dp(8);top.addView(calendar,calendarLp);calendar.setOnClickListener(v->startActivity(new Intent(MainActivity.this,CalendarActivity.class)));HeaderGlyph hamburger=new HeaderGlyph(this,true);LinearLayout.LayoutParams menuLp=new LinearLayout.LayoutParams(dp(46),dp(46));top.addView(hamburger,menuLp);hamburger.setOnClickListener(v->showHamburgerMenu());
        page.addView(top);

        LinearLayout hero=new LinearLayout(this);
        hero.setOrientation(1);
        hero.setPadding(20,20,20,20);
        GradientDrawable heroBg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{hero1,hero2,hero3});
        heroBg.setCornerRadius(26);
        hero.setBackground(heroBg);
        TextView eyebrow=label("اسکن سریع و مدیریت آسان",12,accentSoft);
        hero.addView(eyebrow);
        TextView heroTitle=label("همه کدها،\nیک‌جا و همیشه در دسترس",23,Color.WHITE);
        heroTitle.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
        LinearLayout.LayoutParams htp=new LinearLayout.LayoutParams(-1,-2);htp.topMargin=8;hero.addView(heroTitle,htp);
        TextView heroSub=label("ذخیره، دسته‌بندی و بازیابی QRها فقط روی گوشی شما",12,heroMuted);
        LinearLayout.LayoutParams hsp=new LinearLayout.LayoutParams(-1,-2);hsp.topMargin=7;hero.addView(heroSub,hsp);
        LinearLayout stats=new LinearLayout(this);
        stats.setGravity(Gravity.CENTER_VERTICAL);
        stats.setPadding(0,16,0,0);
        TextView count=label("▦  "+db.count()+" کد ذخیره‌شده",12,Color.WHITE);
        count.setPadding(12,8,12,8);count.setBackground(rounded(0x3346d9d0,30));
        stats.addView(count);
        TextView foldersCount=label("▣  "+db.folderCount()+" پوشه",12,Color.WHITE);
        foldersCount.setPadding(12,8,12,8);
        LinearLayout.LayoutParams fcp=new LinearLayout.LayoutParams(-2,-2);fcp.leftMargin=8;stats.addView(foldersCount,fcp);
        hero.addView(stats);
        page.addView(hero);

        TextView section=label("شروع سریع",16,ink);
        section.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
        LinearLayout.LayoutParams secp=new LinearLayout.LayoutParams(-1,-2);secp.topMargin=22;secp.bottomMargin=10;page.addView(section,secp);

        Button scan=btn("⌗     اسکن QR و بارکد با دوربین",true);
        scan.setTextSize(16);
        scan.setGravity(Gravity.CENTER);
        scan.setPadding(16,16,16,16);
        scan.setBackground(rounded(cyan,20));
        scan.setOnClickListener(v->startScan());
        page.addView(scan,new LinearLayout.LayoutParams(-1,-2));

        LinearLayout row1=new LinearLayout(this);row1.setOrientation(0);
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=10;page.addView(row1,rp);
        Button image=btn("▧  انتخاب از تصویر",false);
        image.setOnClickListener(v->pickImage());
        LinearLayout.LayoutParams half=new LinearLayout.LayoutParams(0,58,1);half.rightMargin=5;row1.addView(image,half);
        Button manual=btn("＋  ساخت QR یا بارکد",false);
        manual.setOnClickListener(v->chooseManualFormat());
        LinearLayout.LayoutParams half2=new LinearLayout.LayoutParams(0,58,1);half2.leftMargin=5;row1.addView(manual,half2);
        Button guided=btn("✎  افزودن با نام و توضیحات دلخواه",false);LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(-1,54);gp.topMargin=9;page.addView(guided,gp);guided.setOnClickListener(v->editRecord(-1,"","","","QR_CODE"));

        LinearLayout row2=new LinearLayout(this);row2.setOrientation(0);
        LinearLayout.LayoutParams r2p=new LinearLayout.LayoutParams(-1,-2);r2p.topMargin=10;page.addView(row2,r2p);
        Button folder=btn("▣  ورود پوشه",false);
        folder.setOnClickListener(v->pickFolder());
        LinearLayout.LayoutParams half3=new LinearLayout.LayoutParams(0,54,1);half3.rightMargin=5;row2.addView(folder,half3);
        Button create=btn("▤  پوشه جدید",false);
        create.setOnClickListener(v->createFolder());
        LinearLayout.LayoutParams half4=new LinearLayout.LayoutParams(0,54,1);half4.leftMargin=5;row2.addView(create,half4);

        LinearLayout tools=new LinearLayout(this);
        tools.setOrientation(1);
        tools.setPadding(14,14,14,14);
        tools.setBackground(rounded(panel,18));
        LinearLayout.LayoutParams toolp=new LinearLayout.LayoutParams(-1,-2);
        toolp.topMargin=10;
        page.addView(tools,toolp);
        TextView toolsTitle=label("ابزارهای آرشیو",14,ink);
        toolsTitle.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
        tools.addView(toolsTitle,new LinearLayout.LayoutParams(-1,-2));

        LinearLayout toolRow1=new LinearLayout(this);
        toolRow1.setOrientation(0);
        LinearLayout.LayoutParams tr1p=new LinearLayout.LayoutParams(-1,-2);
        tr1p.topMargin=12;
        tools.addView(toolRow1,tr1p);
        Button update=small("به‌روزرسانی");
        update.setTextColor(accentSoft);
        update.setGravity(Gravity.CENTER);
        update.setMaxLines(1);
        LinearLayout.LayoutParams toolHalf1=new LinearLayout.LayoutParams(0,48,1);
        toolHalf1.rightMargin=5;
        toolRow1.addView(update,toolHalf1);
        update.setOnClickListener(v->checkForUpdates());
        Button journal=small("ژورنال");
        journal.setTextColor(0xffffd27a);
        journal.setGravity(Gravity.CENTER);
        journal.setMaxLines(1);
        LinearLayout.LayoutParams toolHalf2=new LinearLayout.LayoutParams(0,48,1);
        toolHalf2.leftMargin=5;
        toolRow1.addView(journal,toolHalf2);
        journal.setOnClickListener(v->showJournal(-1));

        LinearLayout toolRow2=new LinearLayout(this);
        toolRow2.setOrientation(0);
        LinearLayout.LayoutParams tr2p=new LinearLayout.LayoutParams(-1,-2);
        tr2p.topMargin=9;
        tools.addView(toolRow2,tr2p);
        // Template-management shortcut hidden from the main tools area as requested.

        LinearLayout toolRow3=new LinearLayout(this);
        toolRow3.setOrientation(0);
        LinearLayout.LayoutParams tr3p=new LinearLayout.LayoutParams(-1,-2);
        tr3p.topMargin=9;
        tools.addView(toolRow3,tr3p);
        Button shareApp=small("اشتراک‌گذاری برنامه");
        shareApp.setTextColor(cyan);
        shareApp.setGravity(Gravity.CENTER);
        shareApp.setMaxLines(1);
        LinearLayout.LayoutParams toolHalf5=new LinearLayout.LayoutParams(0,48,1);
        toolHalf5.rightMargin=5;
        toolRow3.addView(shareApp,toolHalf5);
        shareApp.setOnClickListener(v->shareAppApk());
        Button shareArchive=small("اشتراک‌گذاری آرشیو");
        shareArchive.setTextColor(cyan);
        shareArchive.setGravity(Gravity.CENTER);
        shareArchive.setMaxLines(1);
        LinearLayout.LayoutParams toolHalf6=new LinearLayout.LayoutParams(0,48,1);
        toolHalf6.leftMargin=5;
        toolRow3.addView(shareArchive,toolHalf6);
        shareArchive.setOnClickListener(v->shareArchiveFile());
        LinearLayout toolRow4=new LinearLayout(this);toolRow4.setOrientation(0);LinearLayout.LayoutParams tr4p=new LinearLayout.LayoutParams(-1,-2);tr4p.topMargin=9;tools.addView(toolRow4,tr4p);
        bubbleToggleButton=small(getSharedPreferences("qrsaver",MODE_PRIVATE).getBoolean("bubble_enabled",false)?"خاموش کردن حباب شناور":"فعال‌سازی پس‌زمینه و حباب");bubbleToggleButton.setTextColor(cyan);bubbleToggleButton.setGravity(Gravity.CENTER);LinearLayout.LayoutParams bubblep=new LinearLayout.LayoutParams(-1,48);toolRow4.addView(bubbleToggleButton,bubblep);bubbleToggleButton.setOnClickListener(v->toggleBackgroundBubble());
        LinearLayout backupRow=new LinearLayout(this);backupRow.setOrientation(0);LinearLayout.LayoutParams backupRowParams=new LinearLayout.LayoutParams(-1,-2);backupRowParams.topMargin=8;tools.addView(backupRow,backupRowParams);
        Button backupNow=small("پشتیبان‌گیری الآن");backupNow.setTextColor(cyan);backupNow.setGravity(Gravity.CENTER);LinearLayout.LayoutParams backupHalf1=new LinearLayout.LayoutParams(0,48,1);backupHalf1.rightMargin=4;backupRow.addView(backupNow,backupHalf1);backupNow.setOnClickListener(v->manualBackupNow());
        Button restoreBackup=small("بازیابی نسخه پشتیبان");restoreBackup.setTextColor(cyan);restoreBackup.setGravity(Gravity.CENTER);LinearLayout.LayoutParams backupHalf2=new LinearLayout.LayoutParams(0,48,1);backupHalf2.leftMargin=4;backupRow.addView(restoreBackup,backupHalf2);restoreBackup.setOnClickListener(v->chooseBackupRestore());
        Button exportBackup=small("ذخیره بک‌آپ در حافظه گوشی");exportBackup.setTextColor(cyan);exportBackup.setGravity(Gravity.CENTER);LinearLayout.LayoutParams backupExportParams=new LinearLayout.LayoutParams(-1,44);backupExportParams.topMargin=6;tools.addView(exportBackup,backupExportParams);exportBackup.setOnClickListener(v->chooseBackupExport());
        Button desktopSync=small("انتقال مستقیم با بلوتوث");desktopSync.setTextColor(cyan);desktopSync.setGravity(Gravity.CENTER);LinearLayout.LayoutParams desktopSyncParams=new LinearLayout.LayoutParams(-1,48);desktopSyncParams.topMargin=7;tools.addView(desktopSync,desktopSyncParams);desktopSync.setOnClickListener(v->showBluetoothTransferDialog());
        Button wifiDirect=small("انتقال مستقیم با Wi-Fi Direct");wifiDirect.setTextColor(cyan);wifiDirect.setGravity(Gravity.CENTER);LinearLayout.LayoutParams wifiDirectParams=new LinearLayout.LayoutParams(-1,48);wifiDirectParams.topMargin=6;tools.addView(wifiDirect,wifiDirectParams);wifiDirect.setOnClickListener(v->showWifiDirectTransferDialog());
        LinearLayout transferRow=new LinearLayout(this);transferRow.setOrientation(0);LinearLayout.LayoutParams transferRowParams=new LinearLayout.LayoutParams(-1,46);transferRowParams.topMargin=5;tools.addView(transferRow,transferRowParams);
        Button shareBt=small("انتقال بکاپ با QR");shareBt.setGravity(Gravity.CENTER);transferRow.addView(shareBt,new LinearLayout.LayoutParams(0,46,1));shareBt.setOnClickListener(v->showQrBackupTransferDialog());
        Button importBt=small("ادغام فایل دریافتی");importBt.setGravity(Gravity.CENTER);LinearLayout.LayoutParams importBtParams=new LinearLayout.LayoutParams(0,46,1);importBtParams.leftMargin=6;transferRow.addView(importBt,importBtParams);importBt.setOnClickListener(v->chooseBackupMerge());
        backupStatusView=label("پشتیبان خودکار: در حال آماده‌سازی…",11,muted);backupStatusView.setGravity(Gravity.RIGHT);LinearLayout.LayoutParams backupStatusParams=new LinearLayout.LayoutParams(-1,-2);backupStatusParams.topMargin=5;tools.addView(backupStatusView,backupStatusParams);

        LinearLayout listHead=new LinearLayout(this);listHead.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lhp=new LinearLayout.LayoutParams(-1,-2);lhp.topMargin=24;lhp.bottomMargin=10;page.addView(listHead,lhp);
        TextView savedTitle=label("آرشیو کدهای من",18,ink);
        savedTitle.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
        listHead.addView(savedTitle,new LinearLayout.LayoutParams(0,-2,1));
        TextView savedHint=label("مدیریت و جست‌وجو",11,muted);listHead.addView(savedHint);
        search=new EditText(this);
        search.setSingleLine(true);search.setTextColor(ink);search.setHintTextColor(muted);
        search.setHint("⌕   جست‌وجو در نام، محتوا یا پوشه");
        search.setTextSize(13);search.setPadding(16,13,16,13);
        search.setBackground(outlined(panel,outline,16));
        search.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
        page.addView(search,new LinearLayout.LayoutParams(-1,-2));
        list=new LinearLayout(this);list.setOrientation(1);list.setPadding(0,12,0,0);
        page.addView(list,new LinearLayout.LayoutParams(-1,-2));
        TextView privacy=label("🔒  اطلاعات شما فقط روی همین گوشی نگهداری می‌شود",10,muted);
        privacy.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams privp=new LinearLayout.LayoutParams(-1,-2);privp.topMargin=24;page.addView(privacy,privp);
        TextView versionFooter=label("نسخه فعلی این دستگاه: "+BuildConfig.VERSION_NAME,11,cyan);versionFooter.setGravity(Gravity.CENTER);LinearLayout.LayoutParams vfp=new LinearLayout.LayoutParams(-1,-2);vfp.topMargin=18;page.addView(versionFooter,vfp);
        TextView creatorFooter=label("Created by Mostafa · Chosenone",12,ink);creatorFooter.setGravity(Gravity.CENTER);creatorFooter.setTypeface(uiBold);LinearLayout.LayoutParams cfp=new LinearLayout.LayoutParams(-1,-2);cfp.topMargin=7;page.addView(creatorFooter,cfp);
        TextView rightsFooter=label("© All rights reserved. All rights belong to Mostafa.",10,muted);rightsFooter.setGravity(Gravity.CENTER);LinearLayout.LayoutParams rtfp=new LinearLayout.LayoutParams(-1,-2);rtfp.topMargin=3;page.addView(rightsFooter,rtfp);

        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int before,int count){refresh();}
            public void afterTextChanged(Editable e){}
        });
        FrameLayout appHost=new FrameLayout(this);
        appHost.addView(root,new FrameLayout.LayoutParams(-1,-1));
        QCStartupLoading startup=new QCStartupLoading(this);
        appHost.addView(startup,new FrameLayout.LayoutParams(-1,-1));
        setContentView(appHost);
        refresh();
        startup.start(()->{
            appHost.removeView(startup);
            if(isSecurityEnabled())showAppLock(); else appUnlocked=true;
            if(getIntent().getBooleanExtra("quick_scan",false)){getIntent().removeExtra("quick_scan");new Handler().postDelayed(this::startScan,350);}
        });
    }
    static class QCStartupLoading extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Handler handler=new Handler(Looper.getMainLooper());
        long startedAt;
        float progress=0f;
        Runnable finish;
        ValueAnimator animator;
        QCStartupLoading(Context context){super(context);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        void start(Runnable onFinish){
            finish=onFinish;
            startedAt=SystemClock.uptimeMillis();
            animator=ValueAnimator.ofFloat(0f,1f);
            animator.setDuration(10000L);
            animator.setInterpolator(new android.view.animation.LinearInterpolator());
            animator.addUpdateListener(a->{progress=(float)a.getAnimatedValue();invalidate();});
            animator.addListener(new android.animation.AnimatorListenerAdapter(){@Override public void onAnimationEnd(android.animation.Animator a){if(finish!=null)finish.run();}});
            animator.start();
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float w=getWidth(),h=getHeight(),d=getResources().getDisplayMetrics().density;
            canvas.drawColor(Color.rgb(5,13,25));
            float cx=w/2f,cy=h*.39f;
            paint.setStyle(Paint.Style.FILL);paint.setColor(Color.rgb(10,27,43));canvas.drawCircle(cx,cy,104*d,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.5f*d);paint.setColor(Color.rgb(35,91,117));
            for(int i=1;i<=3;i++)canvas.drawCircle(cx,cy,(35+i*23)*d,paint);
            paint.setStrokeWidth(1*d);canvas.drawLine(cx-112*d,cy,cx+112*d,cy,paint);canvas.drawLine(cx,cy-112*d,cx,cy+112*d,paint);
            canvas.save();canvas.rotate(progress*360f,cx,cy);
            paint.setStyle(Paint.Style.FILL);paint.setShader(new SweepGradient(cx,cy,new int[]{0x0038e8d0,0x9938e8d0,0xff38e8d0},null));
            canvas.drawArc(cx-100*d,cy-100*d,cx+100*d,cy+100*d,-92,88,true,paint);paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3*d);paint.setColor(Color.rgb(45,226,204));
            canvas.drawArc(cx-100*d,cy-100*d,cx+100*d,cy+100*d,-90,progress*360f,false,paint);
            canvas.restore();
            paint.setStyle(Paint.Style.FILL);paint.setColor(Color.rgb(37,218,198));paint.setTypeface(Typeface.create("sans-serif-black",Typeface.BOLD));paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(34*d);canvas.drawText("QC",cx,cy+11*d,paint);
            paint.setTextSize(12*d);paint.setLetterSpacingCompat(.18f);canvas.drawText("BANK",cx,cy+34*d,paint);
            paint.setLetterSpacingCompat(0f);
            float titleY=h*.61f;
            paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));paint.setTextSize(19*d);paint.setColor(Color.WHITE);
            boolean fa="fa".equals(getContext().getSharedPreferences("qrsaver",Context.MODE_PRIVATE).getString("language","fa"));
            canvas.drawText(fa?"در حال آماده‌سازی QC BANK":"INITIALIZING QC BANK",cx,titleY,paint);
            paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));paint.setTextSize(10*d);paint.setColor(Color.rgb(145,177,198));
            String[] stages=fa?new String[]{"راه‌اندازی هسته برنامه","بررسی آرشیو و اطلاعات","آماده‌سازی ابزارهای اسکن","بررسی امنیت و پایداری"}:new String[]{"BOOTING APPLICATION CORE","CHECKING ARCHIVE & DATA","INITIALIZING SCANNER TOOLS","VERIFYING SECURITY & STABILITY"};
            int stage=Math.min(3,(int)(progress*4));canvas.drawText(stages[stage],cx,titleY+27*d,paint);
            float barW=Math.min(w-76*d,290*d),barY=h*.72f;
            paint.setColor(Color.rgb(24,49,68));canvas.drawRoundRect(cx-barW/2,barY,cx+barW/2,barY+5*d,3*d,3*d,paint);
            paint.setColor(Color.rgb(39,225,199));canvas.drawRoundRect(cx-barW/2,barY,cx-barW/2+barW*progress,barY+5*d,3*d,3*d,paint);
            paint.setTextSize(11*d);paint.setColor(Color.rgb(185,211,224));canvas.drawText(Math.round(progress*100)+"%",cx,barY+27*d,paint);
            paint.setTextSize(9*d);paint.setColor(Color.rgb(91,126,150));canvas.drawText("SECURE • LOCAL • READY",cx,h*.88f,paint);
        }
    }
    void removeLegacyRootBankFolder(){Cursor records=db.folderRecords("بانک");while(records.moveToNext()){long id=records.getLong(0);deleteQrImage(id);db.delete(id);}records.close();db.deleteFolderTree("بانک");db.clearLegacyRootBank();}
    void toggleBackgroundBubble(){
        boolean enabled=getSharedPreferences("qrsaver",MODE_PRIVATE).getBoolean("bubble_enabled",false);
        if(enabled){confirmChange("خاموش کردن حباب","سرویس پس‌زمینه و حباب شناور متوقف شود؟",()->{getSharedPreferences("qrsaver",MODE_PRIVATE).edit().putBoolean("bubble_enabled",false).apply();Intent stop=new Intent(this,FloatingBubbleService.class);stop.setAction(FloatingBubbleService.ACTION_STOP);startService(stop);if(bubbleToggleButton!=null)bubbleToggleButton.setText("فعال‌سازی پس‌زمینه و حباب");toast("حباب شناور خاموش شد");});return;}
        confirmChange("فعال‌سازی حالت پس‌زمینه","سرویس اعلان‌دار QC BANK و حباب شناور فعال شود؟ برای نمایش حباب باید مجوز نمایش روی برنامه‌های دیگر را بدهی.",()->{
            if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)){Intent i=new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()));startActivityForResult(i,16);}
            else startBubbleService();
        });
    }
    void startBubbleService(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},78);return;}
        activateBubbleService();
    }
    void activateBubbleService(){
        getSharedPreferences("qrsaver",MODE_PRIVATE).edit().putBoolean("bubble_enabled",true).apply();
        Intent i=new Intent(this,FloatingBubbleService.class);
        if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
        if(bubbleToggleButton!=null)bubbleToggleButton.setText("خاموش کردن حباب شناور");
        toast("حالت پس‌زمینه و حباب فعال شد");
    }
    void scheduleAutoBackup(){
        if(backupRunnable!=null)backupHandler.removeCallbacks(backupRunnable);
        backupRunnable=()->{if(!backupRunning)createAutomaticBackup(false);};
        backupHandler.postDelayed(backupRunnable,2200);
    }
    File backupDirectory(){
        File dir=new File(getFilesDir(),"QCBackups");
        if(!dir.exists())dir.mkdirs();
        return dir;
    }
    String sha256(File file)throws Exception{
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(file)){byte[] b=new byte[16384];int n;while((n=in.read(b))>0)digest.update(b,0,n);}
        StringBuilder out=new StringBuilder();for(byte x:digest.digest())out.append(String.format(Locale.US,"%02x",x&255));return out.toString();
    }
    void zipFile(ZipOutputStream zip,File file,String entry)throws Exception{
        zip.putNextEntry(new ZipEntry(entry));
        try(InputStream in=new FileInputStream(file)){byte[] b=new byte[16384];int n;while((n=in.read(b))>0)zip.write(b,0,n);}
        zip.closeEntry();
    }
    String databaseSignature(File dbFile,File imageDir){
        StringBuilder sig=new StringBuilder().append(dbFile.lastModified()).append(':').append(dbFile.length());
        File[] images=imageDir.listFiles();if(images!=null){Arrays.sort(images,Comparator.comparing(File::getName));for(File f:images)if(f.isFile())sig.append('|').append(f.getName()).append(':').append(f.length()).append(':').append(f.lastModified());}
        return sig.toString();
    }
    synchronized File createBackupArchive()throws Exception{
        db.getWritableDatabase();
        // Rebuild any missing/empty QR image before taking the archive snapshot.
        // This prevents records from being counted while their PNG assets are silently omitted.
        ensureAllQrImages();
        int recordCount=0;
        ArrayList<File> requiredImages=new ArrayList<>();
        Cursor imageCheck=db.search("");
        try{
            while(imageCheck.moveToNext()){
                recordCount++;
                File image=qrImageFile(imageCheck.getLong(0));
                if(!image.isFile()||image.length()==0)
                    throw new IOException("تصویر QR رکورد «"+imageCheck.getString(1)+"» ساخته نشد؛ بکاپ ناقص متوقف شد.");
                requiredImages.add(image);
            }
        }finally{imageCheck.close();}
        File snapshot=new File(getCacheDir(),"QC-Man-Snapshot-"+UUID.randomUUID()+".sqlite");
        long now=System.currentTimeMillis();
        File target=new File(getCacheDir(),"QC-Man-Backup-"+now+"-"+UUID.randomUUID()+".qcbak");
        try{
            // VACUUM INTO creates a consistent SQLite snapshot and includes committed WAL data.
            db.getWritableDatabase().execSQL("VACUUM INTO ?",new Object[]{snapshot.getAbsolutePath()});
            if(!snapshot.exists()||snapshot.length()==0)throw new IOException("ساخت تصویر پایدار دیتابیس ناموفق بود");
            File images=new File(getFilesDir(),"qr-images");
            String hash=sha256(snapshot);
            try(FileOutputStream fos=new FileOutputStream(target);ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(fos))){
                zipFile(zip,snapshot,"database/qrsaver.db");
                ArrayList<String> imageManifest=new ArrayList<>();
                File[] files=requiredImages.toArray(new File[0]);
                if(files.length!=recordCount)throw new IOException("تعداد تصاویر مرجع با تعداد رکوردها تطبیق ندارد؛ بکاپ متوقف شد.");
                Arrays.sort(files,Comparator.comparing(File::getName));
                for(File image:files){
                    byte[] content=zipImageWithRetry(zip,image);
                    imageManifest.add("image="+image.getName()+"|"+content.length+"|"+sha256(content));
                }
                zip.putNextEntry(new ZipEntry("manifest.txt"));
                StringBuilder manifest=new StringBuilder("format=QC-MAN-BACKUP-V2\ncreated=").append(now)
                    .append("\ndatabase_sha256=").append(hash).append("\nimage_count=").append(imageManifest.size()).append('\n');
                for(String line:imageManifest)manifest.append(line).append('\n');
                zip.write(manifest.toString().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();zip.finish();fos.getFD().sync();
            }
            if(!target.exists()||target.length()==0)throw new IOException("فایل پشتیبان خالی ساخته شد");
            return target;
        }catch(Exception e){
            if(target.exists())target.delete();
            throw e;
        }finally{if(snapshot.exists())snapshot.delete();}
    }
    byte[] zipImageWithRetry(ZipOutputStream zip,File image)throws Exception{
        byte[] content=null;Exception last=null;
        for(int attempt=1;attempt<=4;attempt++){
            try(ByteArrayOutputStream bytes=new ByteArrayOutputStream();InputStream input=new FileInputStream(image)){
                byte[] buffer=new byte[8192];int count;while((count=input.read(buffer))>0)bytes.write(buffer,0,count);
                content=bytes.toByteArray();break;
            }catch(IOException e){last=e;if(attempt<4)Thread.sleep(150L*attempt);}
        }
        if(content==null)throw new IOException("تصویر "+image.getName()+" در حال استفاده است؛ برای جلوگیری از بکاپ ناقص عملیات متوقف شد",last);
        zip.putNextEntry(new ZipEntry("images/"+image.getName()));
        zip.write(content);zip.closeEntry();
        return content;
    }
    String sha256(byte[] content)throws Exception{
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(content);
        StringBuilder out=new StringBuilder();for(byte x:digest)out.append(String.format(Locale.US,"%02x",x&255));return out.toString();
    }
    void copyFile(File src,File dst)throws Exception{
        File parent=dst.getParentFile();if(parent!=null&&!parent.exists())parent.mkdirs();
        try(InputStream in=new FileInputStream(src);OutputStream out=new FileOutputStream(dst)){byte[] b=new byte[16384];int n;while((n=in.read(b))>0)out.write(b,0,n);out.flush();}
    }
    static final long BACKUP_RETENTION_MS=30L*24L*60L*60L*1000L;
    void rotateInternalBackups(){
        File[] files=backupDirectory().listFiles((d,n)->n.endsWith(".qcbak"));
        if(files==null)return;long cutoff=System.currentTimeMillis()-BACKUP_RETENTION_MS;
        for(File file:files)if(file.isFile()&&file.lastModified()<cutoff)file.delete();
    }
    void copyBackupToDownloads(File backup){
        if(Build.VERSION.SDK_INT<29)return;
        Uri uri=null;
        try{
            ContentValues values=new ContentValues();values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME,backup.getName());
            values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE,"application/zip");
            values.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/QC-Man-Backups");
            values.put(android.provider.MediaStore.MediaColumns.IS_PENDING,1);
            uri=getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
            if(uri==null)throw new IOException("ساخت فایل در پوشه دانلود ممکن نشد");
            try(InputStream in=new FileInputStream(backup);OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("فایل مقصد باز نشد");byte[] b=new byte[16384];int n;while((n=in.read(b))>0)out.write(b,0,n);out.flush();}
            ContentValues ready=new ContentValues();ready.put(android.provider.MediaStore.MediaColumns.IS_PENDING,0);getContentResolver().update(uri,ready,null,null);
            rotateDownloadBackups();
        }catch(Exception e){if(uri!=null)getContentResolver().delete(uri,null,null);android.util.Log.e("QCManBackup","Downloads backup failed",e);}
    }
    void rotateDownloadBackups(){
        if(Build.VERSION.SDK_INT<29)return;
        Cursor c=null;try{
            String[] projection={android.provider.MediaStore.MediaColumns._ID,android.provider.MediaStore.MediaColumns.DATE_MODIFIED};
            c=getContentResolver().query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,projection,android.provider.MediaStore.MediaColumns.RELATIVE_PATH+"=?",new String[]{Environment.DIRECTORY_DOWNLOADS+"/QC-Man-Backups/"},null);
            if(c==null)return;long cutoff=System.currentTimeMillis()/1000L-(30L*24L*60L*60L);
            while(c.moveToNext()){long modified=c.getLong(1);if(modified>0&&modified<cutoff){Uri old=android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI,c.getLong(0));getContentResolver().delete(old,null,null);}}
        }catch(Exception e){android.util.Log.w("QCManBackup","Backup rotation failed",e);}finally{if(c!=null)c.close();}
    }
    boolean createAutomaticBackup(boolean force){
        if(backupRunning||db==null)return false;backupRunning=true;
        File archive=null;
        try{
            db.getWritableDatabase();
            Cursor checkpoint=db.getWritableDatabase().rawQuery("PRAGMA wal_checkpoint(FULL)",null);while(checkpoint.moveToNext()){}checkpoint.close();
            File database=getDatabasePath("qrsaver.db");File images=new File(getFilesDir(),"qr-images");
            String signature=databaseSignature(database,images);
            android.content.SharedPreferences prefs=getSharedPreferences("qrsaver_backup",MODE_PRIVATE);
            String old=prefs.getString("signature","");
            long last=prefs.getLong("last_backup",0L);
            if(!force&&signature.equals(old)&&System.currentTimeMillis()-last<86400000L){updateBackupStatus("پشتیبان خودکار فعال است · آخرین نسخه: "+new java.text.SimpleDateFormat("yyyy/MM/dd  HH:mm",new Locale("fa")).format(new Date(last)));return true;}
            archive=createBackupArchive();
            File saved=new File(backupDirectory(),"QC-Man-Backup-"+System.currentTimeMillis()+".qcbak");
            copyFile(archive,saved);rotateInternalBackups();copyBackupToDownloads(saved);
            prefs.edit().putString("signature",signature).putLong("last_backup",System.currentTimeMillis()).putString("last_file",saved.getName()).apply();
            updateBackupStatus("پشتیبان خودکار آماده است · "+new java.text.SimpleDateFormat("yyyy/MM/dd  HH:mm",new Locale("fa")).format(new Date()));
            return true;
        }catch(Exception e){
            android.util.Log.e("QCManBackup","Automatic backup failed",e);
            updateBackupStatus("خطا در پشتیبان‌گیری؛ فضای خالی حافظه را بررسی کن");
            return false;
        }finally{if(archive!=null&&archive.exists())archive.delete();backupRunning=false;}
    }
    void updateBackupStatus(String text){runOnUiThread(()->{if(backupStatusView!=null)backupStatusView.setText(text);});}
    void manualBackupNow(){
        confirmChange("ساخت نسخه پشتیبان","یک نسخه کامل از دیتابیس، تمام پوشه‌ها، توضیحات، سوابق و تصاویر QR و بارکد ساخته شود؟",()->{
            createAutomaticBackup(true);
            File[] files=backupDirectory().listFiles((d,n)->n.endsWith(".qcbak"));
            if(files!=null&&files.length>0)toast("نسخه پشتیبان در حافظه برنامه و پوشه Download/QC-Man-Backups ذخیره شد");
            else toast("ساخت نسخه پشتیبان ناموفق بود؛ فضای حافظه را بررسی کن");
        });
    }
    void chooseBackupExport(){
        confirmChange("ذخیره نسخه پشتیبان","یک فایل پشتیبان کامل برای ذخیره در پوشه دلخواه گوشی ساخته شود؟",()->{
            try{
                File backup=createBackupArchive();Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/zip");i.putExtra(Intent.EXTRA_TITLE,"QC-Man-Backup-"+System.currentTimeMillis()+".qcbak");pendingBackupExport=backup.getAbsolutePath();startActivityForResult(i,17);
            }catch(Exception e){toast("ساخت بک‌آپ ناموفق بود: "+e.getMessage());}
        });
    }
    String pendingBackupExport="";
    void writeBackupToUri(Uri uri){
        File f=new File(pendingBackupExport);try(InputStream in=new FileInputStream(f);OutputStream out=getContentResolver().openOutputStream(uri)){byte[] b=new byte[16384];int n;while((n=in.read(b))>0)out.write(b,0,n);out.flush();toast("نسخه پشتیبان در محل انتخاب‌شده ذخیره شد");}catch(Exception e){toast("ذخیره فایل پشتیبان ناموفق بود");}finally{f.delete();pendingBackupExport="";}
    }
    void chooseBackupRestore(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/zip");startActivityForResult(i,18);
    }
    // Offline QR backup transfer: one-way export/import, independent of Wi-Fi.
    final ArrayList<String> qrTransferReceived=new ArrayList<>();
    String qrTransferId="";
    int qrTransferExpected=-1;
    boolean pendingQrTransferReceive=false;
    static final int QR_TRANSFER_GALLERY_REQ=23;

    void showQrBackupTransferDialog(){
        new AlertDialog.Builder(this).setTitle("انتقال آفلاین بکاپ با QR")
            .setMessage("یک‌طرفه انتقال بده: اگر این دستگاه فرستنده است «ارسال بکاپ» و اگر مقصد است «دریافت بکاپ» را انتخاب کن. اطلاعات مقصد فقط پس از تکمیل و تأیید، ادغام می‌شوند.")
            .setPositiveButton("ارسال بکاپ با QR",(d,w)->startQrBackupExport())
            .setNegativeButton("دریافت با دوربین",(d,w)->startQrBackupCameraReceive())
            .setNeutralButton("دریافت تصاویر از گالری",(d,w)->pickQrTransferImages())
            .show();
    }

    void startQrBackupExport(){
        confirmChange("ساخت QRهای بکاپ","از دیتابیس و تصاویر این دستگاه یک بکاپ کامل ساخته و به QRهای شماره‌گذاری‌شده تبدیل شود؟",()->{
            ProgressDialog progress=new ProgressDialog(this);progress.setMessage("در حال ساخت QRهای بکاپ…");progress.setCancelable(false);progress.show();
            new AsyncTask<Void,Void,List<String>>(){
                String error="";
                protected List<String> doInBackground(Void...v){try{File archive=createBackupArchive();try{return QrBackupProtocol.splitFile(archive,QrBackupProtocol.DEFAULT_CHUNK_BYTES);}finally{archive.delete();}}catch(Exception e){error=e.getMessage()==null?"خطای ساخت بکاپ":e.getMessage();return null;}}
                protected void onPostExecute(List<String> parts){if(progress.isShowing())progress.dismiss();if(parts==null){toast("ساخت QR ناموفق بود: "+error);return;}showQrTransferViewer(parts);}
            }.execute();
        });
    }

    void showQrTransferViewer(List<String> parts){
        final int[] index={0};
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(12,8,12,8);
        TextView status=label("",13,ink);status.setGravity(Gravity.CENTER);box.addView(status);
        ImageView image=new ImageView(this);image.setAdjustViewBounds(true);image.setScaleType(ImageView.ScaleType.FIT_CENTER);LinearLayout.LayoutParams imageLp=new LinearLayout.LayoutParams(-1,dp(360));imageLp.topMargin=8;box.addView(image,imageLp);
        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER);Button previous=btn("قبلی",false),next=btn("بعدی",true);controls.addView(previous,new LinearLayout.LayoutParams(0,48,1));LinearLayout.LayoutParams nextLp=new LinearLayout.LayoutParams(0,48,1);nextLp.leftMargin=8;controls.addView(next,nextLp);box.addView(controls);
        Runnable render=()->{try{String payload=parts.get(index[0]);BitMatrix matrix=new QRCodeWriter().encode(payload,BarcodeFormat.QR_CODE,900,900,new EnumMap<EncodeHintType,Object>(EncodeHintType.class){{put(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M);put(EncodeHintType.MARGIN,2);}});Bitmap bitmap=Bitmap.createBitmap(900,900,Bitmap.Config.ARGB_8888);for(int y=0;y<900;y++)for(int x=0;x<900;x++)bitmap.setPixel(x,y,matrix.get(x,y)?Color.BLACK:Color.WHITE);image.setImageBitmap(bitmap);status.setText("قطعه "+(index[0]+1)+" از "+parts.size()+" — QR را کامل اسکن کن");previous.setEnabled(index[0]>0);next.setText(index[0]==parts.size()-1?"پایان":"بعدی");}catch(Exception e){toast("ساخت تصویر QR ناموفق بود: "+e.getMessage());}};
        previous.setOnClickListener(v->{if(index[0]>0){index[0]--;render.run();}});
        next.setOnClickListener(v->{if(index[0]<parts.size()-1){index[0]++;render.run();}else toast("نمایش QRهای بکاپ تمام شد");});
        new AlertDialog.Builder(this).setTitle("ارسال بکاپ با QR").setView(box).setNegativeButton("بستن",null).setNeutralButton("ذخیره همه تصاویر در گالری",(d,w)->saveQrTransferImages(parts)).show();
        render.run();
    }

    void saveQrTransferImages(List<String> parts){
        if(Build.VERSION.SDK_INT<29){toast("ذخیره مستقیم دسته‌ای در گالری در این نسخه اندروید پشتیبانی نمی‌شود؛ از نمایش پشت‌سرهم QR استفاده کن.");return;}
        ProgressDialog progress=new ProgressDialog(this);progress.setMessage("در حال ذخیره "+parts.size()+" تصویر QR در گالری…");progress.setCancelable(false);progress.show();
        new AsyncTask<Void,Void,Integer>(){
            String error="";
            int savedImages=0; protected Integer doInBackground(Void...v){try{for(int i=0;i<parts.size();i++){BitMatrix matrix=new QRCodeWriter().encode(parts.get(i),BarcodeFormat.QR_CODE,900,900,new EnumMap<EncodeHintType,Object>(EncodeHintType.class){{put(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M);put(EncodeHintType.MARGIN,2);}});Bitmap bitmap=Bitmap.createBitmap(900,900,Bitmap.Config.ARGB_8888);for(int y=0;y<900;y++)for(int x=0;x<900;x++)bitmap.setPixel(x,y,matrix.get(x,y)?Color.BLACK:Color.WHITE);ContentValues values=new ContentValues();values.put(MediaStore.Images.Media.DISPLAY_NAME,String.format(Locale.ROOT,"QCBANK-%05d.png",i+1));values.put(MediaStore.Images.Media.MIME_TYPE,"image/png");values.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/QC BANK Transfer");Uri uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);if(uri==null)throw new IOException("ساخت فایل تصویر در گالری ناموفق بود");try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("ذخیره تصویر ناموفق بود");bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}finally{bitmap.recycle();}savedImages++;}return savedImages;}catch(Exception e){error=e.getMessage()==null?"خطای ذخیره تصاویر":e.getMessage();return null;}}
            protected void onPostExecute(Integer count){if(progress.isShowing())progress.dismiss();if(count!=null)toast(count+" تصویر QR در پوشه Pictures/QC BANK Transfer ذخیره شد");else toast("ذخیره تصاویر ناقص ماند ("+savedImages+" تصویر): "+error);}
        }.execute();
    }

    void startQrBackupCameraReceive(){
        qrTransferReceived.clear();qrTransferId="";qrTransferExpected=-1;pendingQrTransferReceive=true;
        toast("قطعه اول بکاپ را اسکن کن؛ پس از هر اسکن، اسکن قطعه بعدی آغاز می‌شود.");
        startScan();
    }

    void pickQrTransferImages(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.setType("image/*");intent.addCategory(Intent.CATEGORY_OPENABLE);intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);startActivityForResult(intent,QR_TRANSFER_GALLERY_REQ);
    }

    void handleQrTransferPayload(String payload){
        try{
            QrBackupProtocol.Part part=QrBackupProtocol.parse(payload);
            if(qrTransferId.isEmpty()){qrTransferId=part.transferId;qrTransferExpected=part.count;}
            if(!qrTransferId.equals(part.transferId)||qrTransferExpected!=part.count)throw new IOException("این QR متعلق به انتقال دیگری است؛ قطعات را با هم مخلوط نکن.");
            if(!qrTransferReceived.contains(payload))qrTransferReceived.add(payload);
            if(qrTransferReceived.size()<qrTransferExpected){toast("دریافت قطعه "+qrTransferReceived.size()+" از "+qrTransferExpected+"؛ QR بعدی را اسکن کن.");startScan();return;}
            pendingQrTransferReceive=false;
            finishQrTransferReceive(new ArrayList<>(qrTransferReceived));
        }catch(Exception e){toast("QR دریافت نشد: "+e.getMessage());startScan();}
    }

    void finishQrTransferReceive(List<String> payloads){
        ProgressDialog progress=new ProgressDialog(this);progress.setMessage("در حال بازسازی و بررسی بکاپ…");progress.setCancelable(false);progress.show();
        new AsyncTask<Void,Void,File>(){
            String error="";
            protected File doInBackground(Void...v){try{byte[] archive=QrBackupProtocol.assemble(payloads);File file=new File(getCacheDir(),"QCBANK-QR-"+System.currentTimeMillis()+".qcbak");try(FileOutputStream out=new FileOutputStream(file)){out.write(archive);out.getFD().sync();}return file;}catch(Exception e){error=e.getMessage()==null?"خطای بازسازی":e.getMessage();return null;}}
            protected void onPostExecute(File file){if(progress.isShowing())progress.dismiss();if(file==null){toast("بازسازی بکاپ ناموفق بود: "+error);return;}confirmChange("تأیید ادغام بکاپ QR","تمام قطعات دریافت شدند و هش فایل معتبر است. اطلاعات این بکاپ به آرشیو فعلی اضافه شود؟ داده‌های قبلی حذف نمی‌شوند.",()->mergeQrTransferFile(file));}
        }.execute();
    }

    void mergeQrTransferFile(File file){
        ProgressDialog progress=new ProgressDialog(this);progress.setMessage("در حال ادغام بکاپ دریافتی…");progress.setCancelable(false);progress.show();
        new AsyncTask<Void,Void,Integer>(){
            String error="";
            protected Integer doInBackground(Void...v){try{return mergeBackupArchive(file);}catch(Exception e){error=e.getMessage()==null?"خطای ادغام":e.getMessage();return null;}finally{file.delete();}}
            protected void onPostExecute(Integer count){if(progress.isShowing())progress.dismiss();if(count!=null){refresh();createAutomaticBackup(true);toast("انتقال QR کامل شد؛ "+count+" رکورد جدید اضافه شد.");}else toast("ادغام بکاپ QR ناموفق بود: "+error);}
        }.execute();
    }

    void importQrTransferImages(Intent data){
        ArrayList<String> payloads=new ArrayList<>();
        try{
            if(data.getClipData()!=null){for(int i=0;i<data.getClipData().getItemCount();i++)scanQrTransferImage(data.getClipData().getItemAt(i).getUri(),payloads);}
            else if(data.getData()!=null)scanQrTransferImage(data.getData(),payloads);
            if(payloads.isEmpty())throw new IOException("در تصاویر انتخاب‌شده QR انتقال QC BANK پیدا نشد.");
            finishQrTransferReceive(payloads);
        }catch(Exception e){toast("خواندن تصاویر QR ناموفق بود: "+e.getMessage());}
    }

    void scanQrTransferImage(Uri uri,List<String> payloads)throws Exception{
        Bitmap bitmap;try(InputStream in=getContentResolver().openInputStream(uri)){bitmap=BitmapFactory.decodeStream(in);}
        if(bitmap==null)throw new IOException("یکی از تصاویر قابل خواندن نیست");
        try{Result[] results=decodeResultsFromImage(bitmap);if(results!=null)for(Result result:results)if(result!=null&&result.getText()!=null&&result.getText().startsWith("QCBANKQR1|"))payloads.add(result.getText());}
        finally{bitmap.recycle();}
    }

    void showWifiDirectTransferDialog(){
        new AlertDialog.Builder(this).setTitle("انتقال مستقیم Wi-Fi Direct")
            .setMessage("اتصال مستقیم دستگاه به دستگاه؛ بدون مودم، اینترنت، هات‌اسپات یا وارد کردن IP. برای شروع، ادامه را بزن.")
            .setNegativeButton("انصراف",null)
            .setPositiveButton("ادامه",(d,w)->showWifiDirectActionChoices()).show();
    }
    void showWifiDirectActionChoices(){
        String[] actions={"ارسال بکاپ به رایانه","دریافت بکاپ از رایانه"};
        new AlertDialog.Builder(this).setTitle("چه کاری انجام شود؟")
            .setItems(actions,(d,which)->{
                pendingWifiMode=which==0?"SEND":"RECEIVE";
                startWifiDirectDiscovery();
            }).setNegativeButton("بازگشت",(d,w)->showWifiDirectTransferDialog()).show();
    }
    boolean hasWifiDirectPermissions(){
        if(Build.VERSION.SDK_INT>=33)return checkSelfPermission("android.permission.NEARBY_WIFI_DEVICES")==PackageManager.PERMISSION_GRANTED;
        if(Build.VERSION.SDK_INT>=23)return checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
        return true;
    }
    void startWifiDirectDiscovery(){
        if(!hasWifiDirectPermissions()){
            if(Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{"android.permission.NEARBY_WIFI_DEVICES"},WIFI_DIRECT_PERMISSION_REQ);
            else requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION},WIFI_DIRECT_PERMISSION_REQ);
            return;
        }
        try{
            wifiP2pManager=(WifiP2pManager)getSystemService(Context.WIFI_P2P_SERVICE);
            if(wifiP2pManager==null){toast("این دستگاه سرویس Wi-Fi Direct ندارد");return;}
            wifiP2pChannel=wifiP2pManager.initialize(this,getMainLooper(),()->runOnUiThread(()->toast("ارتباط Wi-Fi Direct قطع شد؛ دوباره تلاش کن")));
            IntentFilter filter=new IntentFilter();
            filter.addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION);
            filter.addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION);
            filter.addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION);
            filter.addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION);
            wifiP2pReceiver=new BroadcastReceiver(){
                @Override public void onReceive(Context context,Intent intent){
                    String action=intent.getAction();
                    if(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION.equals(action)){
                        int state=intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE,-1);
                        if(state!=WifiP2pManager.WIFI_P2P_STATE_ENABLED)toast("Wi-Fi دستگاه خاموش است؛ آن را روشن کن");
                    }else if(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION.equals(action)){
                        if(wifiP2pManager!=null&&wifiP2pChannel!=null)wifiP2pManager.requestPeers(wifiP2pChannel,peers->showWifiDirectPeers(peers));
                    }else if(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION.equals(action)){
                        NetworkInfo network=(NetworkInfo)intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO);
                        if(network!=null&&network.isConnected()&&wifiP2pManager!=null&&wifiP2pChannel!=null)
                            wifiP2pManager.requestConnectionInfo(wifiP2pChannel,info->onWifiDirectConnected(info));
                    }
                }
            };
            if(Build.VERSION.SDK_INT>=33)registerReceiver(wifiP2pReceiver,filter,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(wifiP2pReceiver,filter);
            wifiReceiverRegistered=true;
            wifiSearchProgress=new ProgressDialog(this);
            wifiSearchProgress.setTitle("جست‌وجوی دستگاه‌ها");
            wifiSearchProgress.setMessage("در حال جست‌وجوی رایانه‌های نزدیک با Wi-Fi Direct…");
            wifiSearchProgress.setCancelable(true);
            wifiSearchProgress.setOnCancelListener(d->stopWifiDirect());
            wifiSearchProgress.show();
            wifiPeerDialog=null;
            wifiP2pManager.discoverPeers(wifiP2pChannel,new WifiP2pManager.ActionListener(){
                public void onSuccess(){runOnUiThread(()->toast("جست‌وجو شروع شد؛ QC BANK ویندوز را روشن و حالت Wi-Fi Direct را فعال کن"));}
                public void onFailure(int reason){runOnUiThread(()->{if(wifiSearchProgress!=null&&wifiSearchProgress.isShowing())wifiSearchProgress.dismiss();toast("شروع جست‌وجوی Wi-Fi Direct ناموفق بود؛ کد "+reason);stopWifiDirect();});}
            });
            new Handler(Looper.getMainLooper()).postDelayed(()->{
                if(wifiSearchProgress!=null&&wifiSearchProgress.isShowing())wifiSearchProgress.dismiss();
                if(wifiPeers.isEmpty()&&!wifiTransferStarted){
                    new AlertDialog.Builder(this).setTitle("دستگاهی پیدا نشد")
                        .setMessage("در رایانه باید QC BANK و حالت Wi-Fi Direct فعال باشد. Wi-Fi هر دو دستگاه روشن باشد؛ اتصال به مودم یا اینترنت لازم نیست.")
                        .setPositiveButton("جست‌وجوی دوباره",(d,w)->{stopWifiDirect();startWifiDirectDiscovery();})
                        .setNegativeButton("بستن",(d,w)->stopWifiDirect()).show();
                }
            },12000);
        }catch(Exception e){stopWifiDirect();toast("راه‌اندازی Wi-Fi Direct ناموفق بود: "+e.getMessage());}
    }
    void showWifiDirectPeers(WifiP2pDeviceList list){
        wifiPeers.clear();wifiPeers.addAll(list.getDeviceList());
        if(wifiPeers.isEmpty())return;
        if(wifiSearchProgress!=null&&wifiSearchProgress.isShowing())wifiSearchProgress.dismiss();
        ArrayList<String> names=new ArrayList<>();
        for(WifiP2pDevice peer:wifiPeers)names.add((peer.deviceName==null||peer.deviceName.trim().isEmpty()?"دستگاه ناشناس":peer.deviceName)+" · "+peer.status);
        runOnUiThread(()->{
            if(isFinishing()||wifiTransferStarted)return;
            if(wifiPeerDialog!=null&&wifiPeerDialog.isShowing())wifiPeerDialog.dismiss();
            wifiPeerDialog=new AlertDialog.Builder(this).setTitle("انتخاب دستگاه مقصد")
                .setItems(names.toArray(new String[0]),(d,which)->connectWifiDirectPeer(wifiPeers.get(which)))
                .setNegativeButton("انصراف",(d,w)->stopWifiDirect()).create();
            wifiPeerDialog.show();
        });
    }
    void connectWifiDirectPeer(WifiP2pDevice peer){
        try{
            WifiP2pConfig config=new WifiP2pConfig();
            config.deviceAddress=peer.deviceAddress;
            config.groupOwnerIntent=0;
            ProgressDialog progress=new ProgressDialog(this);
            progress.setMessage("در حال اتصال مستقیم به "+peer.deviceName+"…");progress.setCancelable(false);progress.show();
            wifiP2pManager.connect(wifiP2pChannel,config,new WifiP2pManager.ActionListener(){
                public void onSuccess(){runOnUiThread(()->toast("درخواست اتصال ارسال شد؛ در انتظار تأیید دستگاه مقابل…"));}
                public void onFailure(int reason){runOnUiThread(()->{if(progress.isShowing())progress.dismiss();toast("اتصال Wi-Fi Direct ناموفق بود؛ کد "+reason);});}
            });
            new Handler(Looper.getMainLooper()).postDelayed(()->{if(progress.isShowing())progress.dismiss();},20000);
        }catch(Exception e){toast("اتصال ناموفق بود: "+e.getMessage());}
    }
    void onWifiDirectConnected(WifiP2pInfo info){
        if(wifiTransferStarted||info==null)return;
        wifiTransferStarted=true;
        if(wifiSearchProgress!=null&&wifiSearchProgress.isShowing())wifiSearchProgress.dismiss();
        new AsyncTask<Void,String,String>(){
            String error="";
            protected String doInBackground(Void...v){
                try{
                    if(info.isGroupOwner){
                        try(ServerSocket server=new ServerSocket()){
                            server.setReuseAddress(true);server.bind(new InetSocketAddress(WIFI_DIRECT_PORT),1);server.setSoTimeout(45000);
                            publishProgress("در انتظار اتصال رایانه…");
                            try(Socket socket=server.accept()){socket.setSoTimeout(120000);handleWifiDirectSocket(socket,true);}
                        }
                    }else{
                        if(info.groupOwnerAddress==null)throw new IOException("نشانی اتصال مستقیم دریافت نشد");
                        Socket connected=null;IOException lastError=null;
                        for(int attempt=0;attempt<45&&connected==null;attempt++){
                            Socket candidate=new Socket();
                            try{candidate.connect(new InetSocketAddress(info.groupOwnerAddress,WIFI_DIRECT_PORT),1500);connected=candidate;}
                            catch(IOException retry){lastError=retry;try{candidate.close();}catch(Exception ignored){}try{Thread.sleep(700);}catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new IOException("اتصال لغو شد",interrupted);}}
                        }
                        if(connected==null)throw new IOException("رایانه هنوز درگاه انتقال را آماده نکرده است؛ "+(lastError==null?"":lastError.getMessage()));
                        try(Socket socket=connected){
                            socket.setSoTimeout(120000);
                            handleWifiDirectSocket(socket,false);
                        }
                    }
                    return "OK";
                }catch(Exception e){error=e.getMessage()==null?"خطای انتقال":e.getMessage();return null;}
            }
            protected void onProgressUpdate(String...m){toast(m[0]);}
            protected void onPostExecute(String result){
                if(result!=null)toast("انتقال Wi-Fi Direct با موفقیت پایان یافت");
                else toast("انتقال Wi-Fi Direct ناموفق بود: "+error);
                stopWifiDirect();
            }
        }.execute();
    }
    void handleWifiDirectSocket(Socket socket,boolean androidIsGroupOwner)throws Exception{
        DataInputStream in=new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        DataOutputStream out=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        if(androidIsGroupOwner){
            String command=in.readUTF();
            if("SEND".equals(command))receiveWifiDirectFile(in,out);
            else if("RECEIVE".equals(command))sendWifiDirectFile(out,in);
            else throw new IOException("درخواست دستگاه مقابل معتبر نیست");
        }else{
            out.writeUTF(pendingWifiMode);out.flush();
            if("SEND".equals(pendingWifiMode))sendWifiDirectFile(out,in);
            else receiveWifiDirectFile(in,out);
        }
    }
    void sendWifiDirectFile(DataOutputStream out,DataInputStream in)throws Exception{
        File archive=createBackupArchive();
        try{
            out.writeUTF("QCBANKP2P1");out.writeUTF(archive.getName());out.writeLong(archive.length());out.writeUTF(sha256(archive));out.flush();
            try(InputStream file=new BufferedInputStream(new FileInputStream(archive))){
                byte[] buffer=new byte[32768];int n;while((n=file.read(buffer))!=-1)out.write(buffer,0,n);
            }
            out.flush();
            if(!"OK".equals(in.readUTF()))throw new IOException("تأیید دریافت فایل از رایانه ناموفق بود");
        }finally{archive.delete();}
    }
    void receiveWifiDirectFile(DataInputStream in,DataOutputStream out)throws Exception{
        String magic=in.readUTF();
        if(!"QCBANKP2P1".equals(magic))throw new IOException("شناسه پروتکل انتقال معتبر نیست");
        String name=in.readUTF();long size=in.readLong();String expected=in.readUTF();
        if(size<=0||size>2L*1024*1024*1024)throw new IOException("اندازه فایل پشتیبان معتبر نیست");
        File incoming=new File(getCacheDir(),"QC-BANK-WiFiDirect-"+System.currentTimeMillis()+".qcbak");
        try{
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            try(OutputStream file=new BufferedOutputStream(new FileOutputStream(incoming))){
                byte[] buffer=new byte[32768];long remaining=size;
                while(remaining>0){int n=in.read(buffer,0,(int)Math.min(buffer.length,remaining));if(n<0)throw new EOFException("فایل دریافتی ناقص است");file.write(buffer,0,n);digest.update(buffer,0,n);remaining-=n;}
            }
            StringBuilder actual=new StringBuilder();for(byte b:digest.digest())actual.append(String.format(Locale.US,"%02x",b&255));
            if(!actual.toString().equalsIgnoreCase(expected))throw new IOException("هش فایل دریافتی تطبیق ندارد");
            out.writeUTF("OK");out.flush();
            runOnUiThread(()->new AlertDialog.Builder(this).setTitle("تأیید دریافت بکاپ")
                .setMessage("فایل «"+name+"» با اندازه "+(size/1024)+" کیلوبایت دریافت و صحت آن بررسی شد. اطلاعات به آرشیو فعلی اضافه شود؟")
                .setNegativeButton("انصراف",(d,w)->incoming.delete())
                .setPositiveButton("ادغام",(d,w)->new AsyncTask<Void,Void,Integer>(){
                    String failure="";
                    protected Integer doInBackground(Void...v){try{return mergeBackupArchive(incoming);}catch(Exception e){failure=e.getMessage();return null;}}
                    protected void onPostExecute(Integer count){incoming.delete();if(count!=null){refresh();createAutomaticBackup(true);toast("ادغام بکاپ Wi-Fi Direct انجام شد؛ "+count+" رکورد جدید");}else toast("ادغام ناموفق بود: "+failure);}
                }.execute()).show());
        }catch(Exception e){incoming.delete();throw e;}
    }
    void stopWifiDirect(){
        try{if(wifiP2pManager!=null&&wifiP2pChannel!=null){wifiP2pManager.stopPeerDiscovery(wifiP2pChannel,null);wifiP2pManager.removeGroup(wifiP2pChannel,null);}}catch(Exception ignored){}
        try{if(wifiSearchProgress!=null&&wifiSearchProgress.isShowing())wifiSearchProgress.dismiss();}catch(Exception ignored){}
        try{if(wifiReceiverRegistered&&wifiP2pReceiver!=null){unregisterReceiver(wifiP2pReceiver);wifiReceiverRegistered=false;}}catch(Exception ignored){}
        wifiTransferStarted=false;wifiPeers.clear();pendingWifiMode="";
    }
    void showBluetoothTransferDialog(){
        new AlertDialog.Builder(this).setTitle("انتقال مستقیم با بلوتوث")
            .setMessage("انتقال از طریق بلوتوث خود اندروید انجام می‌شود و به Wi-Fi، هات‌اسپات، اینترنت یا IP نیاز ندارد. برای ادامه، یکی از عملیات را انتخاب کن.")
            .setNegativeButton("انصراف",null)
            .setPositiveButton("انتخاب عملیات",(dialog,which)->showBluetoothActionChoices()).show();
    }
    void showBluetoothActionChoices(){
        String[] actions={"ارسال بکاپ از طریق بلوتوث","دریافت بکاپ بلوتوثی"};
        new AlertDialog.Builder(this).setTitle("چه کاری انجام شود؟")
            .setItems(actions,(dialog,which)->{
                if(which==0)shareBackupForTransfer();
                else chooseBackupMerge();
            }).setNegativeButton("بازگشت",(d,w)->showBluetoothTransferDialog()).show();
    }
    void shareBackupForTransfer(){
        ProgressDialog progress=new ProgressDialog(this);
        progress.setTitle("آماده‌سازی انتقال بلوتوث");
        progress.setMessage("در حال ساخت بکاپ کامل و بررسی تصاویر…");
        progress.setCancelable(false);progress.show();
        new AsyncTask<Void,Void,File>(){
            String error="";
            protected File doInBackground(Void...v){
                File archive=null;
                try{
                    archive=createBackupArchive();
                    File shareDir=new File(getCacheDir(),"share");
                    if(!shareDir.exists()&&!shareDir.mkdirs())throw new IOException("ساخت پوشه اشتراک‌گذاری ناموفق بود");
                    File shared=new File(shareDir,"QC-BANK-Bluetooth-"+System.currentTimeMillis()+".qcbak");
                    copyFile(archive,shared);
                    return shared;
                }catch(Exception e){error=e.getMessage()==null?"ساخت بکاپ ناموفق بود":e.getMessage();return null;}
                finally{if(archive!=null&&archive.exists())archive.delete();}
            }
            protected void onPostExecute(File shared){
                if(progress.isShowing())progress.dismiss();
                if(shared==null){toast("آماده‌سازی انتقال ناموفق بود: "+error);return;}
                shareFile(shared,"application/zip","QC BANK Bluetooth Backup");
            }
        }.execute();
    }
    void chooseBackupMerge(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/zip","application/octet-stream"});startActivityForResult(i,20);
    }
    void mergeBackupFromUri(Uri uri){
        ProgressDialog progress=new ProgressDialog(this);progress.setMessage("در حال ادغام نسخه پشتیبان…");progress.setCancelable(false);progress.show();
        new AsyncTask<Void,Void,Integer>(){
            String error="";
            protected Integer doInBackground(Void...v){File file=new File(getCacheDir(),"QC-BANK-Bluetooth-"+System.currentTimeMillis()+".qcbak");try(InputStream in=getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(file)){if(in==null)throw new IOException("فایل انتخاب‌شده قابل خواندن نیست");byte[] b=new byte[16384];int n;while((n=in.read(b))>0)out.write(b,0,n);out.flush();return mergeBackupArchive(file);}catch(Exception e){error=e.getMessage()==null?"خطای فایل":e.getMessage();return null;}finally{file.delete();}}
            protected void onPostExecute(Integer count){if(progress.isShowing())progress.dismiss();if(count!=null){refresh();createAutomaticBackup(true);toast("ادغام انجام شد؛ "+count+" رکورد جدید اضافه شد");}else toast("ادغام ناموفق بود: "+error);}
        }.execute();
    }
    void showDesktopSyncDialog(){
        ProgressDialog searching=new ProgressDialog(this);
        searching.setTitle("جست‌وجوی دستگاه‌ها");
        searching.setMessage("در حال پیدا کردن رایانه‌های QC BANK روی شبکه محلی…");
        searching.setCancelable(false);
        searching.show();
        new AsyncTask<Void,Void,ArrayList<String>>(){
            String failure="";
            protected ArrayList<String> doInBackground(Void... ignored){
                java.util.LinkedHashMap<String,String> found=new java.util.LinkedHashMap<>();
                java.net.DatagramSocket socket=null;
                try{
                    socket=new java.net.DatagramSocket(48762);
                    socket.setReuseAddress(true);
                    socket.setSoTimeout(850);
                    long until=System.currentTimeMillis()+9000;
                    byte[] buffer=new byte[2048];
                    while(System.currentTimeMillis()<until){
                        java.net.DatagramPacket packet=new java.net.DatagramPacket(buffer,buffer.length);
                        try{socket.receive(packet);}catch(java.net.SocketTimeoutException timeout){continue;}
                        String message=new String(packet.getData(),packet.getOffset(),packet.getLength(),StandardCharsets.UTF_8).trim();
                        String[] parts=message.split("\\|",-1);
                        if(parts.length!=5||!"QCBANKDISCOVERY".equals(parts[0])||!"1".equals(parts[1]))continue;
                        String ip=packet.getAddress().getHostAddress();
                        int port;try{port=Integer.parseInt(parts[3]);}catch(Exception bad){continue;}
                        String key=parts[4];
                        if(port<1||port>65535||!key.matches("[A-Za-z0-9_-]{43}")||!isValidDesktopIp(ip))continue;
                        String name;
                        try{name=new String(android.util.Base64.decode(parts[2],android.util.Base64.DEFAULT),StandardCharsets.UTF_8);}catch(Exception bad){name="رایانه QC BANK";}
                        if(name.trim().isEmpty())name="رایانه QC BANK";
                        String row=name+"  •  آماده اتصال";
                        found.put(ip+"|"+port+"|"+key,row);
                    }
                }catch(Exception e){failure=e.getMessage()==null?"خطا در جست‌وجوی شبکه":e.getMessage();}
                finally{if(socket!=null)socket.close();}
                ArrayList<String> result=new ArrayList<>();
                for(java.util.Map.Entry<String,String> item:found.entrySet())result.add(item.getKey()+"\n"+item.getValue());
                return result;
            }
            protected void onPostExecute(ArrayList<String> devices){
                if(searching.isShowing())searching.dismiss();
                if(devices==null||devices.isEmpty()){
                    String reason=failure.isEmpty()?"هیچ رایانه‌ای پیدا نشد. هر دو دستگاه باید روی یک شبکه Wi-Fi یا هات‌اسپات باشند؛ قابلیت جداسازی دستگاه‌ها (AP/client isolation) نباید فعال باشد و فایروال ویندوز باید به QC BANK در شبکه Private اجازه دسترسی بدهد.":failure;
                    new AlertDialog.Builder(MainActivity.this).setTitle("دستگاهی پیدا نشد").setMessage(reason+"\n\nجست‌وجو را پس از بررسی شبکه دوباره انجام بده.").setPositiveButton("تلاش دوباره",(d,w)->showDesktopSyncDialog()).setNegativeButton("بستن",null).show();
                    return;
                }
                String[] labels=new String[devices.size()];
                for(int i=0;i<devices.size();i++)labels[i]=devices.get(i).substring(devices.get(i).indexOf('\n')+1);
                final int[] selected={0};
                new AlertDialog.Builder(MainActivity.this).setTitle("دستگاه‌های QC BANK پیدا شدند")
                    .setSingleChoiceItems(labels,0,(d,w)->selected[0]=w)
                    .setNegativeButton("انصراف",null)
                    .setPositiveButton("اتصال به دستگاه انتخاب‌شده",(d,w)->{
                        String[] pair=devices.get(selected[0]).split("\\n",2);
                        String[] data=pair[0].split("\\|",-1);
                        if(data.length!=3){toast("اطلاعات دستگاه معتبر نیست");return;}
                        String base="http://"+data[0]+":"+data[1];
                        new AlertDialog.Builder(MainActivity.this).setTitle("تأیید اتصال")
                            .setMessage("اتصال و همگام‌سازی با دستگاه «"+labels[selected[0]]+"» انجام شود؟\n\nاطلاعات موجود حذف نمی‌شوند.")
                            .setNegativeButton("لغو",null).setPositiveButton("تأیید",(confirm,which)->syncWithDesktop(base,data[2])).show();
                    }).show();
            }
        }.execute();
    }
    String normalizePairingDigits(String value){
        StringBuilder out=new StringBuilder(value.length());
        for(int i=0;i<value.length();i++){char ch=value.charAt(i);if(ch>=0x06F0&&ch<=0x06F9)out.append((char)('0'+ch-0x06F0));else if(ch>=0x0660&&ch<=0x0669)out.append((char)('0'+ch-0x0660));else out.append(ch);}
        return out.toString();
    }
    boolean isValidDesktopIp(String ip){
        if(!ip.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))return false;
        String[] parts=ip.split("\\.");
        for(String part:parts){int value;try{value=Integer.parseInt(part);}catch(Exception e){return false;}if(value>255)return false;}
        return true;
    }
    // Desktop pairing accepts only a dotted IPv4 and a short-lived four-digit local code.
    void syncWithDesktop(String base,String token){
        final String pairingToken=token==null?"":token.trim();
        if(!pairingToken.matches("[A-Za-z0-9_-]{43}")){toast("شناسه نشست معتبر نیست؛ دوباره دستگاه را جست‌وجو کن");return;}
        ProgressDialog progress=new ProgressDialog(this);progress.setTitle("همگام‌سازی QC BANK");progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);progress.setMax(100);progress.setProgress(0);progress.setMessage("آماده‌سازی اتصال…");progress.setCancelable(false);progress.show();
        new AsyncTask<Void,Integer,String>(){
            int added=0;String failure="";
            protected void onProgressUpdate(Integer... values){if(progress.isShowing()&&values.length>0){int p=values[0];progress.setProgress(p);progress.setMessage(p<15?"بررسی اتصال و مجوز دستگاه…":p<20?"ساخت نسخه پشتیبان گوشی…":p<62?"ارسال اطلاعات گوشی به رایانه…":p<92?"دریافت اطلاعات رایانه…":"اعتبارسنجی و ادغام امن اطلاعات…");}}
            protected String doInBackground(Void...v){
                File phoneBackup=null,desktopBackup=null;java.net.HttpURLConnection con=null;
                try{
                    publishProgress(5);
                    java.net.URL healthUrl=new java.net.URL(base+"/health");
                    java.net.HttpURLConnection probe=(java.net.HttpURLConnection)healthUrl.openConnection();
                    probe.setRequestMethod("GET");probe.setConnectTimeout(10000);probe.setReadTimeout(10000);probe.setUseCaches(false);probe.setInstanceFollowRedirects(false);
                    probe.setRequestProperty("Connection","close");probe.setRequestProperty("Accept-Encoding","identity");probe.setRequestProperty("Accept","text/plain");
                    probe.setRequestProperty("Authorization","Bearer "+pairingToken);
                    int healthCode=probe.getResponseCode();String healthBody="";
                    InputStream healthStream=healthCode>=200&&healthCode<400?probe.getInputStream():probe.getErrorStream();
                    if(healthStream!=null){try(InputStream healthIn=healthStream){ByteArrayOutputStream healthOut=new ByteArrayOutputStream();byte[] hb=new byte[512];int hn;while((hn=healthIn.read(hb))>0)healthOut.write(hb,0,hn);healthBody=new String(healthOut.toByteArray(),StandardCharsets.UTF_8).trim();}}
                    probe.disconnect();
                    if(healthCode!=200||!"QC-BANK-SYNC/1".equals(healthBody)){
                        if(healthCode==401&&healthBody.contains("PAIRING_CODE_EXPIRED"))throw new IOException("نشست اتصال منقضی شده است. در رایانه سینک را دوباره شروع کن.");
                        if(healthCode==401&&healthBody.contains("PAIRING_CODE_INVALID"))throw new IOException("شناسه نشست معتبر نیست. دوباره دستگاه را جست‌وجو کن.");
                        throw new IOException("پیش‌بررسی اتصال ناموفق بود؛ HTTP "+healthCode+" "+healthBody+". اتصال شبکه و مجوز QC BANK در فایروال را بررسی کن.");
                    }
                    publishProgress(15);
                    phoneBackup=createBackupArchive();
                    publishProgress(20);
                    java.net.URL postUrl=new java.net.URL(base+"/sync");
                    con=(java.net.HttpURLConnection)postUrl.openConnection();con.setRequestMethod("POST");con.setConnectTimeout(20000);con.setReadTimeout(120000);con.setUseCaches(false);con.setInstanceFollowRedirects(false);con.setDoOutput(true);con.setRequestProperty("Connection","close");con.setRequestProperty("Accept-Encoding","identity");con.setRequestProperty("Authorization","Bearer "+pairingToken);con.setRequestProperty("Content-Type","application/zip");con.setFixedLengthStreamingMode(phoneBackup.length());
                    try(OutputStream out=con.getOutputStream();InputStream in=new FileInputStream(phoneBackup)){byte[] b=new byte[16384];int n;long sent=0,total=Math.max(1,phoneBackup.length());while((n=in.read(b))>0){out.write(b,0,n);sent+=n;publishProgress(20+(int)Math.min(40,(sent*40)/total));}out.flush();}
                    int code=con.getResponseCode();if(code!=200){String message="";try(InputStream in=con.getErrorStream()){if(in!=null){ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] z=new byte[4096];int n;while((n=in.read(z))>0)b.write(z,0,n);message=new String(b.toByteArray(),StandardCharsets.UTF_8);}}throw new IOException("ارسال اطلاعات ناموفق بود؛ HTTP "+code+" "+message);}
                    con.disconnect();con=null;
                    publishProgress(62);
                    java.net.URL getUrl=new java.net.URL(base+"/backup");
                    con=(java.net.HttpURLConnection)getUrl.openConnection();con.setRequestMethod("GET");con.setConnectTimeout(20000);con.setReadTimeout(120000);con.setUseCaches(false);con.setInstanceFollowRedirects(false);con.setRequestProperty("Connection","close");con.setRequestProperty("Accept-Encoding","identity");con.setRequestProperty("Accept","application/zip");con.setRequestProperty("Authorization","Bearer "+pairingToken);
                    if(con.getResponseCode()!=200)throw new IOException("دریافت اطلاعات لپ‌تاپ ناموفق بود؛ HTTP "+con.getResponseCode());
                    desktopBackup=new File(getCacheDir(),"QC-Desktop-Sync-"+System.currentTimeMillis()+".qcbak");
                    int expectedLength=con.getContentLength();
                    try(InputStream in=con.getInputStream();FileOutputStream out=new FileOutputStream(desktopBackup)){byte[] b=new byte[16384];int n;long received=0;while((n=in.read(b))>0){out.write(b,0,n);received+=n;if(expectedLength>0)publishProgress(62+(int)Math.min(28,(received*28)/expectedLength));}out.flush();if(expectedLength>0&&received!=expectedLength)throw new IOException("حجم فایل دریافتی با مقدار اعلام‌شده تطبیق ندارد");}
                    publishProgress(92);
                    added=mergeBackupArchive(desktopBackup);
                    publishProgress(100);
                    return "OK";
                }catch(Exception e){
                    failure=e.getMessage()==null?"خطای ارتباط":e.getMessage();
                    String lower=failure.toLowerCase(java.util.Locale.ROOT);
                    if(lower.contains("timeout")||lower.contains("timed out")||lower.contains("refused")||lower.contains("unreachable")||lower.contains("failed to connect")||lower.contains("no route")){
                        failure="ارتباط با رایانه برقرار نشد. بررسی کن هر دو دستگاه روی یک شبکه Wi-Fi یا هات‌اسپات باشند و فایروال ویندوز اجازه دسترسی QC BANK در شبکه Private را بدهد. بعضی شبکه‌ها ارتباط مستقیم دستگاه‌ها را مسدود می‌کنند.\n\n"+failure;
                    }
                    return null;
                }
                finally{if(con!=null)con.disconnect();if(phoneBackup!=null)phoneBackup.delete();if(desktopBackup!=null)desktopBackup.delete();}
            }
            protected void onPostExecute(String result){
                if(progress.isShowing())progress.dismiss();
                if(result!=null){refresh();createAutomaticBackup(true);new AlertDialog.Builder(MainActivity.this).setTitle("همگام‌سازی انجام شد").setMessage("اتصال برقرار شد و "+added+" رکورد جدید از لپ‌تاپ به گوشی اضافه شد. اطلاعات قبلی حذف نشدند.").setPositiveButton("باشه",null).show();}
                else new AlertDialog.Builder(MainActivity.this).setTitle("همگام‌سازی ناموفق بود").setMessage(failure+"\n\nاتصال Wi-Fi و اجازه دسترسی QC BANK در فایروال ویندوز را بررسی کن.").setPositiveButton("باشه",null).show();
            }
        }.execute();
    }
    int mergeBackupArchive(File archive)throws Exception{
        File staging=new File(getCacheDir(),"desktop-sync-merge");if(staging.exists())deleteTree(staging);staging.mkdirs();
        File extractedDb=new File(staging,"qrsaver.db"),images=new File(staging,"images");images.mkdirs();
        String expectedHash=null;int expectedImageCount=-1;boolean foundDb=false;
        HashMap<String,String[]> expectedImages=new HashMap<>();
        try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(new FileInputStream(archive)))){
            ZipEntry entry;byte[] b=new byte[16384];
            while((entry=zip.getNextEntry())!=null){String name=entry.getName();
                if(name.equals("manifest.txt")){
                    ByteArrayOutputStream text=new ByteArrayOutputStream();int n;while((n=zip.read(b))>0)text.write(b,0,n);
                    for(String line:new String(text.toByteArray(),StandardCharsets.UTF_8).split("\\n")){
                        if(line.startsWith("database_sha256="))expectedHash=line.substring("database_sha256=".length()).trim();
                        else if(line.startsWith("image_count=")){try{expectedImageCount=Integer.parseInt(line.substring("image_count=".length()).trim());}catch(Exception bad){throw new IOException("تعداد تصاویر در manifest معتبر نیست");}}
                        else if(line.startsWith("image=")){
                            String[] parts=line.substring("image=".length()).split("\\|",-1);
                            if(parts.length!=3||!parts[0].matches("qr_[0-9]+\\.png")||!parts[1].matches("[0-9]+")||!parts[2].matches("(?i)[0-9a-f]{64}"))throw new IOException("مشخصات تصویر در manifest معتبر نیست");
                            if(expectedImages.put(parts[0],new String[]{parts[1],parts[2]})!=null)throw new IOException("تصویر تکراری در manifest ثبت شده است");
                        }
                    }
                }
                else if(name.equals("database/qrsaver.db")){try(FileOutputStream out=new FileOutputStream(extractedDb)){int n;while((n=zip.read(b))>0)out.write(b,0,n);}foundDb=true;}
                else if(name.startsWith("images/")&&name.matches("images/qr_[0-9]+\\.png")){File target=new File(images,name.substring(7));try(FileOutputStream out=new FileOutputStream(target)){int n;while((n=zip.read(b))>0)out.write(b,0,n);}}
                zip.closeEntry();
            }
        }
        if(!foundDb||expectedHash==null||!sha256(extractedDb).equals(expectedHash))throw new IOException("فایل پشتیبان لپ‌تاپ معتبر نیست یا هش آن تطبیق ندارد");
        if(expectedImageCount>=0){
            File[] received=images.listFiles(file->file.isFile()&&file.getName().matches("qr_[0-9]+\\.png"));
            int actualCount=received==null?0:received.length;
            if(expectedImageCount!=actualCount||expectedImageCount!=expectedImages.size())throw new IOException("تعداد تصاویر بکاپ با manifest تطبیق ندارد؛ انتقال ناقص است");
            for(Map.Entry<String,String[]> item:expectedImages.entrySet()){
                File image=new File(images,item.getKey());String[] meta=item.getValue();
                if(!image.isFile()||image.length()!=Long.parseLong(meta[0])||!sha256(image).equalsIgnoreCase(meta[1]))throw new IOException("تصویر "+item.getKey()+" ناقص است یا هش آن تطبیق ندارد");
            }
        }
        SQLiteDatabase incoming=SQLiteDatabase.openDatabase(extractedDb.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY);
        try{
            Cursor incomingRows=incoming.rawQuery("SELECT id,name FROM qr",null);
            try{
                while(incomingRows.moveToNext()){
                    File image=new File(images,"qr_"+incomingRows.getLong(0)+".png");
                    if(!image.isFile()||image.length()==0)
                        throw new IOException("تصویر رکورد «"+incomingRows.getString(1)+"» در بکاپ وجود ندارد؛ ادغام برای جلوگیری از انتقال ناقص متوقف شد.");
                }
            }finally{incomingRows.close();}
            if(!createAutomaticBackup(true))throw new IOException("تهیه نسخه امن پیش از همگام‌سازی ناموفق بود");
        }catch(Exception validationError){incoming.close();throw validationError;}
        SQLiteDatabase target=db.getWritableDatabase();int added=0;HashMap<Long,Long> idMap=new HashMap<>();
        target.beginTransaction();
        try{
            Cursor folders=incoming.rawQuery("SELECT path FROM folders",null);while(folders.moveToNext())db.addFolderPath(folders.getString(0));folders.close();
            Cursor records=incoming.rawQuery("SELECT id,name,value,folder,description,format,marked FROM qr",null);
            while(records.moveToNext()){
                long oldId=records.getLong(0);String name=records.getString(1),value=records.getString(2),folder=records.getString(3),description=records.isNull(4)?"":records.getString(4),format=records.isNull(5)?"QR_CODE":records.getString(5);int marked=records.isNull(6)?0:records.getInt(6);
                Cursor exists=target.rawQuery("SELECT id FROM qr WHERE name=? AND value=? AND folder=? AND description=? AND format=? LIMIT 1",new String[]{name,value,folder,description,format});
                long newId;if(exists.moveToFirst())newId=exists.getLong(0);else{ContentValues item=new ContentValues();item.put("name",name);item.put("value",value);item.put("folder",folder);item.put("description",description);item.put("format",format);item.put("marked",marked);newId=target.insert("qr",null,item);added++;}exists.close();idMap.put(oldId,newId);
            }records.close();
            Cursor templates=incoming.rawQuery("SELECT name,folder FROM bank_templates_v2",null);while(templates.moveToNext()){ContentValues item=new ContentValues();item.put("name",templates.getString(0));item.put("folder",templates.getString(1));target.insertWithOnConflict("bank_templates_v2",null,item,SQLiteDatabase.CONFLICT_IGNORE);}templates.close();
            Cursor meta=incoming.rawQuery("SELECT key,value FROM bank_template_meta",null);while(meta.moveToNext()){ContentValues item=new ContentValues();item.put("key",meta.getString(0));item.put("value",meta.getString(1));target.insertWithOnConflict("bank_template_meta",null,item,SQLiteDatabase.CONFLICT_IGNORE);}meta.close();
            Cursor history=incoming.rawQuery("SELECT qr_id,action,old_name,old_description,old_value,old_format,new_name,new_description,new_value,new_format,created_at FROM qr_history",null);
            while(history.moveToNext()){long oldQr=history.getLong(0);Long mapped=idMap.get(oldQr);if(mapped==null)continue;long created=history.getLong(10);Cursor duplicate=target.rawQuery("SELECT 1 FROM qr_history WHERE qr_id=? AND action=? AND created_at=? LIMIT 1",new String[]{String.valueOf(mapped),history.getString(1),String.valueOf(created)});boolean found=duplicate.moveToFirst();duplicate.close();if(found)continue;ContentValues h=new ContentValues();h.put("qr_id",mapped);h.put("action",history.getString(1));h.put("old_name",history.isNull(2)?null:history.getString(2));h.put("old_description",history.isNull(3)?null:history.getString(3));h.put("old_value",history.isNull(4)?null:history.getString(4));h.put("old_format",history.isNull(5)?null:history.getString(5));h.put("new_name",history.isNull(6)?null:history.getString(6));h.put("new_description",history.isNull(7)?null:history.getString(7));h.put("new_value",history.isNull(8)?null:history.getString(8));h.put("new_format",history.isNull(9)?null:history.getString(9));h.put("created_at",created);target.insert("qr_history",null,h);}history.close();
            Cursor calendarTable=incoming.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='calendar_events'",null);
            boolean hasCalendar=calendarTable.moveToFirst();calendarTable.close();
            if(hasCalendar){
                Cursor calendarEvents=incoming.rawQuery("SELECT event_date,title,created_at FROM calendar_events",null);
                while(calendarEvents.moveToNext()){
                    String eventDate=calendarEvents.getString(0),eventTitle=calendarEvents.getString(1),createdAt=calendarEvents.isNull(2)?null:calendarEvents.getString(2);
                    Cursor duplicate=target.rawQuery("SELECT 1 FROM calendar_events WHERE event_date=? AND title=? LIMIT 1",new String[]{eventDate,eventTitle});
                    boolean exists=duplicate.moveToFirst();duplicate.close();
                    if(!exists){ContentValues event=new ContentValues();event.put("event_date",eventDate);event.put("title",eventTitle);if(createdAt!=null)event.put("created_at",createdAt);target.insert("calendar_events",null,event);}
                }
                calendarEvents.close();
            }
            // Copy and validate image assets before marking the database transaction
            // successful. A failed image write must not leave committed QR rows without PNGs.
            File liveImages=new File(getFilesDir(),"qr-images");if(!liveImages.exists()&&!liveImages.mkdirs())throw new IOException("ساخت پوشه تصاویر مقصد ناموفق بود");
            ArrayList<File> createdImages=new ArrayList<>();
            try{
                for(Map.Entry<Long,Long> pair:idMap.entrySet()){
                    File src=new File(images,"qr_"+pair.getKey()+".png");
                    File dst=new File(liveImages,"qr_"+pair.getValue()+".png");
                    if(!src.isFile()||src.length()==0)throw new IOException("تصویر رکورد "+pair.getKey()+" در فایل ورودی وجود ندارد؛ ادغام لغو شد.");
                    if(!dst.exists()){createdImages.add(dst);copyFile(src,dst);if(!dst.isFile()||dst.length()!=src.length())throw new IOException("کپی تصویر رکورد "+pair.getKey()+" کامل نشد.");}
                }
                target.setTransactionSuccessful();
            }catch(Exception imageError){
                for(File created:createdImages)if(created.exists())created.delete();
                throw imageError;
            }
        }finally{target.endTransaction();incoming.close();}
        deleteTree(staging);ensureAllQrImages();return added;
    }
    void validateBackupImages(List<String> manifestLines,File images)throws Exception{
        String countLine=null;HashMap<String,String[]> expected=new HashMap<>();
        for(String line:manifestLines){
            if(line.startsWith("image_count="))countLine=line.substring("image_count=".length()).trim();
            else if(line.startsWith("image=")){
                String[] parts=line.substring("image=".length()).split("\\|",-1);
                if(parts.length!=3||!parts[0].matches("qr_[0-9]+\\.png")||!parts[1].matches("[0-9]+")||!parts[2].matches("(?i)[0-9a-f]{64}"))throw new IOException("مشخصات تصویر در manifest معتبر نیست");
                if(expected.put(parts[0],new String[]{parts[1],parts[2]})!=null)throw new IOException("تصویر تکراری در manifest ثبت شده است");
            }
        }
        if(countLine==null)return;
        int count;try{count=Integer.parseInt(countLine);}catch(Exception e){throw new IOException("تعداد تصاویر در manifest معتبر نیست");}
        File[] files=images.listFiles(file->file.isFile()&&file.getName().matches("qr_[0-9]+\\.png"));
        int actual=files==null?0:files.length;
        if(count<0||count!=actual||count!=expected.size())throw new IOException("تعداد تصاویر بازیابی با manifest تطبیق ندارد");
        for(Map.Entry<String,String[]> item:expected.entrySet()){
            File image=new File(images,item.getKey());String[] meta=item.getValue();
            if(!image.isFile()||image.length()!=Long.parseLong(meta[0])||!sha256(image).equalsIgnoreCase(meta[1]))throw new IOException("تصویر "+item.getKey()+" ناقص است یا هش آن تطبیق ندارد");
        }
    }
    void restoreBackupFromUri(Uri uri){
        File staging=new File(getCacheDir(),"restore-qc-backup");if(staging.exists())deleteTree(staging);staging.mkdirs();
        File extractedDb=new File(staging,"qrsaver.db");File extractedImages=new File(staging,"images");extractedImages.mkdirs();
        String expectedHash=null;boolean foundDb=false;ArrayList<String> manifestLines=new ArrayList<>();
        try(InputStream raw=getContentResolver().openInputStream(uri);ZipInputStream zip=new ZipInputStream(new BufferedInputStream(raw))){
            ZipEntry entry;byte[] b=new byte[16384];
            while((entry=zip.getNextEntry())!=null){
                String name=entry.getName();
                if(name.equals("manifest.txt")){
                    ByteArrayOutputStream text=new ByteArrayOutputStream();int n;while((n=zip.read(b))>0)text.write(b,0,n);
                    manifestLines.addAll(Arrays.asList(new String(text.toByteArray(),StandardCharsets.UTF_8).split("\\n")));
                    for(String line:manifestLines)if(line.startsWith("database_sha256="))expectedHash=line.substring("database_sha256=".length()).trim();
                }
                else if(name.equals("database/qrsaver.db")){try(FileOutputStream out=new FileOutputStream(extractedDb)){int n;while((n=zip.read(b))>0)out.write(b,0,n);}foundDb=true;}
                else if(name.startsWith("images/")&&name.matches("images/qr_[0-9]+\\.png")){File outFile=new File(extractedImages,name.substring("images/".length()));try(FileOutputStream out=new FileOutputStream(outFile)){int n;while((n=zip.read(b))>0)out.write(b,0,n);}}
                zip.closeEntry();
            }
            if(!foundDb||expectedHash==null||!sha256(extractedDb).equals(expectedHash))throw new IOException("نسخه پشتیبان ناقص یا دستکاری‌شده است");
            validateBackupImages(manifestLines,extractedImages);
            SQLiteDatabase check=SQLiteDatabase.openDatabase(extractedDb.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY);
            Cursor integrity=check.rawQuery("PRAGMA integrity_check",null);boolean valid=integrity.moveToFirst()&&"ok".equalsIgnoreCase(integrity.getString(0));integrity.close();check.close();if(!valid)throw new IOException("ساختار دیتابیس سالم نیست");
            if(!createAutomaticBackup(true))throw new IOException("تهیه نسخه امن از اطلاعات فعلی ناموفق بود؛ بازیابی برای جلوگیری از خطر متوقف شد");
            db.close();File live=getDatabasePath("qrsaver.db");copyFile(extractedDb,live);new File(live.getAbsolutePath()+"-wal").delete();new File(live.getAbsolutePath()+"-shm").delete();
            File liveImages=new File(getFilesDir(),"qr-images");if(liveImages.exists())deleteTree(liveImages);copyDirectory(extractedImages,liveImages);
            db=new DB(this);db.getWritableDatabase();db.ensureBankDefaults();ensureAllQrImages();refresh();
            getSharedPreferences("qrsaver_backup",MODE_PRIVATE).edit().remove("signature").apply();
            createAutomaticBackup(true);toast("بازیابی کامل شد؛ آرشیو و تصاویر بازگردانی شدند");
        }catch(Exception e){android.util.Log.e("QCManBackup","Restore failed",e);toast("بازیابی انجام نشد: "+e.getMessage());}
        finally{deleteTree(staging);}
    }
    void copyDirectory(File source,File target)throws Exception{
        if(!target.exists())target.mkdirs();File[] files=source.listFiles();if(files==null)return;
        for(File f:files)if(f.isFile())copyFile(f,new File(target,f.getName()));
    }
    void deleteTree(File file){
        if(file==null||!file.exists())return;File[] children=file.listFiles();if(children!=null)for(File child:children)deleteTree(child);file.delete();
    }
    @Override protected void onStop(){super.onStop();scheduleAutoBackup();}
    void confirmChange(String title,String message,Runnable action){new AlertDialog.Builder(this).setTitle(tr(title)).setMessage(tr(message)+"\n\n"+tr("این تغییر فقط پس از تأیید نهایی تو انجام می‌شود.")).setNegativeButton(tr("انصراف"),(d,w)->{if(pendingRecordId!=-1){pendingRecordId=-1;pendingRecordName="";pendingRecordDescription="";pendingRecordFormat="";pendingBankTemplateId=-1;}replaceId=-1;}).setPositiveButton(tr("تأیید نهایی"),(d,w)->action.run()).show();}
    @Override protected void onResume(){super.onResume();if(!appUnlocked&&isSecurityEnabled()&&lockDialog==null)showAppLock();if(bubbleToggleButton!=null)bubbleToggleButton.setText(getSharedPreferences("qrsaver",MODE_PRIVATE).getBoolean("bubble_enabled",false)?"خاموش کردن حباب شناور":"فعال‌سازی پس‌زمینه و حباب");resumePendingUpdate();}
    void resumePendingUpdate(){try{android.content.SharedPreferences prefs=getSharedPreferences("qrsaver",MODE_PRIVATE);long id=prefs.getLong("update_download_id",-1);if(id<0||prefs.getBoolean("update_install_prompted",false))return;DownloadManager dm=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);Cursor c=dm.query(new DownloadManager.Query().setFilterById(id));if(c==null)return;int status=-1;int reason=0;if(c.moveToFirst()){status=c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));reason=c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON));}c.close();if(status==DownloadManager.STATUS_SUCCESSFUL){updateDownloadId=id;installDownloadedUpdate();}else if(status==DownloadManager.STATUS_FAILED){prefs.edit().remove("update_download_id").remove("update_download_version").remove("update_checksum_url").putBoolean("update_install_prompted",false).apply();toast("دانلود به‌روزرسانی ناموفق بود؛ دوباره تلاش کن. کد: "+reason);}}catch(Exception e){android.util.Log.e("QCBANK","Resume update check failed",e);}}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);if(intent.getBooleanExtra("quick_scan",false)){intent.removeExtra("quick_scan");new Handler().postDelayed(this::startScan,350);}}
    void startFolderScan(){
        if(currentFolder==null||currentFolder.trim().isEmpty()){toast("ابتدا یک پوشه را باز کن");return;}
        pendingFolderScan=true;pendingFolderScanTarget=currentFolder;
        startScan();
    }
    void startScan(){
        if(android.os.Build.VERSION.SDK_INT>=23 && checkSelfPermission(android.Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.CAMERA},CAMERA_REQ);return;}
        try { IntentIntegrator i=new IntentIntegrator(this);i.setCaptureActivity(QRScanActivity.class);i.setDesiredBarcodeFormats(IntentIntegrator.ALL_CODE_TYPES);i.setPrompt("QR یا بارکد را مقابل دوربین بگیرید");i.setBeepEnabled(false);i.setOrientationLocked(false);i.initiateScan(); }
        catch(Exception e){toast("اسکنر اجرا نشد: "+e.getMessage());}
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){super.onRequestPermissionsResult(requestCode,permissions,grantResults);if(requestCode==CAMERA_REQ){if(grantResults.length>0&&grantResults[0]==PackageManager.PERMISSION_GRANTED)startScan();else {pendingFolderScan=false;pendingFolderScanTarget="";pendingDesktopPairScan=false;pendingQrTransferReceive=false;new AlertDialog.Builder(this).setTitle("دسترسی دوربین لازم است").setMessage("برای اسکن QR، مجوز دوربین را از تنظیمات برنامه فعال کن.").setPositiveButton("متوجه شدم",null).show();}}else if(requestCode==78){activateBubbleService();}else if(requestCode==WIFI_DIRECT_PERMISSION_REQ){if(grantResults.length>0&&grantResults[0]==PackageManager.PERMISSION_GRANTED)startWifiDirectDiscovery();else toast("برای استفاده از Wi-Fi Direct مجوز دستگاه‌های نزدیک لازم است");}}
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==99){getSharedPreferences("qrsaver",MODE_PRIVATE).edit().remove("update_download_id").remove("update_download_version").remove("update_checksum_url").putBoolean("update_install_prompted",false).apply();updateDownloadId=-1;return;}
        if(requestCode==16){if(Build.VERSION.SDK_INT<23||Settings.canDrawOverlays(this))startBubbleService();else toast("مجوز نمایش حباب داده نشد؛ حالت شناور فعال نشد");return;}
        if(requestCode==17&&resultCode==RESULT_OK&&data!=null&&data.getData()!=null){writeBackupToUri(data.getData());return;}else if(requestCode==17){if(!pendingBackupExport.isEmpty())new File(pendingBackupExport).delete();pendingBackupExport="";return;}
        if(requestCode==18&&resultCode==RESULT_OK&&data!=null&&data.getData()!=null){Uri backupUri=data.getData();confirmChange("تأیید نهایی بازیابی","اطلاعات فعلی با محتوای نسخه پشتیبان جایگزین شود؟ قبل از جایگزینی یک نسخه از اطلاعات فعلی هم نگه می‌داریم.",()->restoreBackupFromUri(backupUri));return;}
        if(requestCode==20&&resultCode==RESULT_OK&&data!=null&&data.getData()!=null){Uri backupUri=data.getData();confirmChange("تأیید ادغام فایل","اطلاعات فایل پشتیبان به آرشیو فعلی اضافه شود؟ رکوردهای موجود حذف یا جایگزین نمی‌شوند.",()->mergeBackupFromUri(backupUri));return;}
        if(requestCode==19&&resultCode==RESULT_OK&&data!=null&&data.getData()!=null){writeFolderExport(data.getData());return;}else if(requestCode==19){if(!pendingFolderExportFile.isEmpty())new File(pendingFolderExportFile).delete();pendingFolderExportFile="";return;}
        if(requestCode==QR_TRANSFER_GALLERY_REQ&&resultCode==RESULT_OK&&data!=null){importQrTransferImages(data);return;}
        IntentResult result=IntentIntegrator.parseActivityResult(requestCode,resultCode,data);
        if(result!=null && result.getContents()!=null) {
            String scanned=result.getContents();
            if(pendingQrTransferReceive){handleQrTransferPayload(scanned);return;}
            if(pendingDesktopPairScan){
                pendingDesktopPairScan=false;
                String[] parts=scanned.split("\\|",-1);
                if(parts.length==4 && "QCBANK".equals(parts[0]) && isValidDesktopIp(parts[1]) && "48761".equals(parts[2]) && normalizePairingDigits(parts[3]).matches("[0-9]{4}")){
                    syncWithDesktop("http://"+parts[1]+":"+parts[2],normalizePairingDigits(parts[3]));
                }else toast("QR اتصال QC BANK معتبر نیست؛ کد را از پنجره اتصال رایانه اسکن کن.");
                return;
            }
            String f=result.getFormatName(); acceptValue(scanned,f==null?"QR_CODE":f); return;
        }
        if(result!=null && result.getContents()==null && pendingQrTransferReceive){pendingQrTransferReceive=false;toast("دریافت QR لغو شد؛ اطلاعاتی تغییر نکرد.");return;}
        if(result!=null && result.getContents()==null && pendingDesktopPairScan){
            pendingDesktopPairScan=false;toast("اسکن اتصال لغو شد؛ اطلاعاتی تغییر نکرد.");
        }
        if(result!=null && result.getContents()==null && pendingFolderScan){pendingFolderScan=false;pendingFolderScanTarget="";toast("اسکن لغو شد؛ چیزی ذخیره نشد");}
        if(result!=null && result.getContents()==null && pendingRecordId!=-1){pendingRecordId=-1;pendingRecordName="";pendingRecordDescription="";pendingRecordFormat="";pendingBankTemplateId=-1;toast("عملیات اسکن لغو شد؛ اطلاعات ذخیره نشد");}
        if(requestCode==15 && resultCode!=RESULT_OK){pendingRecordId=-1;pendingRecordName="";pendingRecordDescription="";pendingRecordFormat="";pendingBankTemplateId=-1;} if(resultCode==RESULT_OK && data!=null && data.getData()!=null) { if(requestCode==10) importImage(data.getData(),""); else if(requestCode==11) importTree(data.getData()); else if(requestCode==12) writeTemplate(data.getData()); else if(requestCode==13) readTemplate(data.getData()); else if(requestCode==14) exportQrImage(data.getData()); else if(requestCode==15) importImageForPending(data.getData()); }
    }
    void acceptValue(String value){acceptValue(value,"QR_CODE");}
    String formatTitle(String f){if(f==null)return "QR";switch(f){case "QR_CODE":return "QR";case "CODE_128":return "Code 128";case "CODE_39":return "Code 39";case "EAN_13":return "EAN-13";case "EAN_8":return "EAN-8";case "UPC_A":return "UPC-A";case "UPC_E":return "UPC-E";case "ITF":return "ITF";case "CODABAR":return "Codabar";case "PDF_417":return "PDF417";case "DATA_MATRIX":return "Data Matrix";case "AZTEC":return "Aztec";default:return f;}}
    void acceptValue(String value,String format){
        if(format==null||format.trim().isEmpty())format="QR_CODE";
        if(pendingFolderScan){
            final String targetFolder=pendingFolderScanTarget;
            pendingFolderScan=false;pendingFolderScanTarget="";
            final String scannedFormat=format;
            EditText name=new EditText(this);name.setSingleLine(true);name.setHint("عنوان کد را وارد کن");
            LinearLayout frame=new LinearLayout(this);frame.setOrientation(1);frame.setPadding(18,14,18,14);frame.setBackground(rounded(hero1,18));
            frame.addView(label("✓ کد شناسایی شد · "+formatTitle(scannedFormat),14,accentSoft));
            name.setTextSize(14);frame.addView(name);
            TextView valueView=label(value,14,ink);valueView.setPadding(0,10,0,10);frame.addView(valueView);
            new AlertDialog.Builder(this).setTitle("افزودن کد به "+targetFolder).setView(frame).setNegativeButton("انصراف",null).setPositiveButton("ذخیره",(d,w)->{
                String entered=name.getText().toString().trim();
                if(entered.isEmpty()){toast("عنوان را وارد کن");return;}
                final String finalName=entered;
                confirmChange("تأیید افزودن کد","کد «"+finalName+"» در پوشهٔ «"+targetFolder+"» ذخیره شود؟",()->{
                    long id=db.add(finalName,value,"",targetFolder,scannedFormat);
                    saveCodeImage(id,value,scannedFormat);currentFolder=targetFolder;refresh();toast("کد در همین پوشه ذخیره شد");
                });
            }).show();
            return;
        }
        final String f=format;
        if(pendingRecordId!=-1){
            final long targetId=pendingRecordId;
            final String finalFormat=pendingRecordFormat==null||pendingRecordFormat.isEmpty()?f:pendingRecordFormat;
            final String finalName=pendingRecordName;
            final String finalDescription=pendingRecordDescription;
            final long templateId=pendingBankTemplateId;
            if(targetId==-2){
                confirmChange("تأیید ثبت کد","کد اسکن‌شده برای «"+finalName+"» ثبت شود؟",()->{
                    long newId=db.add(finalName,value,finalDescription,currentFolder,finalFormat);
                    if(templateId>=0)db.deleteBankTemplate(templateId);
                    saveCodeImage(newId,value,finalFormat);
                    pendingRecordId=-1;pendingRecordName="";pendingRecordDescription="";pendingRecordFormat="";pendingBankTemplateId=-1;
                    refresh();toast("کد با نام آماده ذخیره شد");
                });
            }else{
                Cursor before=db.getRecord(targetId);String oldValue=before.moveToFirst()?before.getString(2):"";before.close();
                confirmChange("تأیید تغییر کد","اطلاعات یا محتوای کد «"+finalName+"» تغییر کند؟",()->{
                    db.updateRecord(targetId,finalName,finalDescription,value,finalFormat,oldValue.equals(value)?"EDIT":"REPLACE");
                    saveCodeImage(targetId,value,finalFormat);
                    pendingRecordId=-1;pendingRecordName="";pendingRecordDescription="";pendingRecordFormat="";pendingBankTemplateId=-1;
                    refresh();toast(oldValue.equals(value)?"اطلاعات کد ویرایش شد":"بارکد جدید جایگزین شد؛ نسخه قبلی در سوابق ماند");
                });
            }
            return;
        }
        if(replaceId>=0){
            final long target=replaceId;
            confirmChange("تأیید جایگزینی","کد قبلی با کد اسکن‌شده جایگزین شود؟",()->{
                db.replaceValue(target,value,f);saveCodeImage(target,value,f);replaceId=-1;refresh();toast("کد جایگزین شد و تصویر جدید ساخته شد");
            });
            return;
        }
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("نام دلخواه کد");
        LinearLayout frame=new LinearLayout(this);frame.setOrientation(1);frame.setPadding(18,14,18,14);frame.setBackground(rounded(hero1,18));
        TextView heading=label("✓  کد شناسایی شد  ·  "+formatTitle(f),14,accentSoft);frame.addView(heading);name.setTextSize(14);frame.addView(name);
        TextView valueView=label(value,15,Color.WHITE);valueView.setPadding(0,10,0,10);frame.addView(valueView);
        frame.addView(label("اگر همین کد است، ادامه را بزن.",11,heroMuted));
        new AlertDialog.Builder(this).setTitle("تأیید کد پیدا‌شده").setView(frame).setNegativeButton("اسکن دوباره",(d,w)->startScan()).setNeutralButton("انصراف",null).setPositiveButton("ادامه",(d,w)->{
            String n=name.getText().toString().trim();if(n.isEmpty())n=formatTitle(f)+" "+System.currentTimeMillis();final String finalName=n;
            confirmChange("تأیید نهایی ذخیره","کد شناسایی‌شده با نام «"+finalName+"» ذخیره شود؟",()->{long id=db.add(finalName,value,currentFolder,f);saveCodeImage(id,value,f);refresh();toast("کد ذخیره شد و تصویرش ساخته شد");});
        }).show();
    }
    void pickImage(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,10);}
    void pickFolder(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);startActivityForResult(i,11);}
    void importImage(Uri uri,String folder){confirmChange("تأیید ورود تصویر","تصویر انتخاب‌شده اسکن شود و کدهای پیدا‌شده به آرشیو اضافه شوند؟",()->{ProgressDialog pd=new ProgressDialog(this);pd.setMessage("در حال بررسی تصویر…");pd.setCancelable(false);pd.show();new AsyncTask<Void,Void,ScanReport>(){protected ScanReport doInBackground(Void...v){ScanReport r=new ScanReport();r.total=1;scanOneImage(uri,folder,r);return r;}protected void onPostExecute(ScanReport r){if(pd.isShowing())pd.dismiss();refresh();showScanReport(r,"گزارش اسکن تصویر");}}.execute();});}
    int importImageNow(Uri uri,String folder){
        try{
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            try(InputStream probe=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(probe,null,bounds);}
            int sample=1;while(Math.max(bounds.outWidth/sample,bounds.outHeight/sample)>3600)sample*=2;
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=sample;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
            Bitmap bitmap;try(InputStream in=getContentResolver().openInputStream(uri)){bitmap=BitmapFactory.decodeStream(in,null,opts);}
            if(bitmap==null)throw new Exception("تصویر قابل خواندن نیست");
            Result[] results=decodeResultsFromImage(bitmap);
            bitmap.recycle();
            if(results==null||results.length==0)throw new Exception("کدی پیدا نشد");
            String n=displayName(uri);if(n.lastIndexOf('.')>0)n=n.substring(0,n.lastIndexOf('.'));
            int added=0;for(int k=0;k<results.length;k++){String itemName=results.length==1?n:n+" ("+(k+1)+")";String fmt=results[k].getBarcodeFormat().name();long id=db.add(itemName,results[k].getText(),folder,fmt);saveCodeImage(id,results[k].getText(),fmt);added++;}return added;
        }catch(OutOfMemoryError e){System.gc();android.util.Log.e("QCMan","Image decode out of memory",e);return 0;}
        catch(Exception e){android.util.Log.e("QCMan","Image decode failed",e);return 0;}
    }
    Result[] decodeResultsFromImage(Bitmap source){
        try{
            int w=source.getWidth(),h=source.getHeight();int[] px=new int[w*h];source.getPixels(px,0,w,0,0,w,h);
            RGBLuminanceSource lum=new RGBLuminanceSource(w,h,px);
            BinaryBitmap bitmap=new BinaryBitmap(new HybridBinarizer(lum));
            LinkedHashMap<String,Result> found=new LinkedHashMap<>();
            // هر نوع کد جداگانه جست‌وجو می‌شود تا وجود QR باعث نادیده‌گرفتن بارکد نشود.
            for(BarcodeFormat format:BarcodeFormat.values()){
                EnumMap<DecodeHintType,Object> hints=new EnumMap<>(DecodeHintType.class);
                hints.put(DecodeHintType.POSSIBLE_FORMATS,Collections.singletonList(format));
                hints.put(DecodeHintType.TRY_HARDER,Boolean.TRUE);
                hints.put(DecodeHintType.ALSO_INVERTED,Boolean.TRUE);
                try{
                    MultiFormatReader reader=new MultiFormatReader();reader.setHints(hints);
                    Result[] matches=new com.google.zxing.multi.GenericMultipleBarcodeReader(reader).decodeMultiple(bitmap,hints);
                    for(Result match:matches)if(match!=null&&match.getText()!=null)found.put(format.name()+"|"+match.getText(),match);
                }catch(Exception ignored){
                    try{
                        MultiFormatReader reader=new MultiFormatReader();reader.setHints(hints);
                        Result match=reader.decodeWithState(bitmap);
                        if(match!=null&&match.getText()!=null)found.put(format.name()+"|"+match.getText(),match);
                    }catch(Exception ignoredAgain){}
                }
            }
            if(!found.isEmpty())return found.values().toArray(new Result[0]);
        }catch(Exception ignored){}
        Result one=decodeFromImage(source);return one==null?new Result[0]:new Result[]{one};
    }
    Result decodeFromImage(Bitmap source){
        int w=source.getWidth(),h=source.getHeight();
        Result r=tryCandidate(source,false);if(r!=null)return r;
        if(w<120||h<120)return null;
        // Center crop plus overlapping 3x3 windows; process one at a time to limit memory use.
        int cw=Math.max(100,(int)(w*.78f)),ch=Math.max(100,(int)(h*.78f));
        r=tryCandidate(Bitmap.createBitmap(source,(w-cw)/2,(h-ch)/2,cw,ch),true);if(r!=null)return r;
        int tw=Math.max(100,(int)(w*.56f)),th=Math.max(100,(int)(h*.56f));
        float[] pos={0f,.22f,.44f};
        for(float py:pos)for(float px:pos){
            int x=Math.min(w-tw,Math.max(0,(int)(px*w))),y=Math.min(h-th,Math.max(0,(int)(py*h)));
            r=tryCandidate(Bitmap.createBitmap(source,x,y,tw,th),true);if(r!=null)return r;
        }
        // Extra edge/corner crops catch QR codes placed close to photo borders.
        int qw=Math.max(100,w/2),qh=Math.max(100,h/2);
        int[][] points={{0,0},{w-qw,0},{0,h-qh},{w-qw,h-qh}};
        for(int[] p:points){r=tryCandidate(Bitmap.createBitmap(source,p[0],p[1],qw,qh),true);if(r!=null)return r;}
        return null;
    }
    Result tryCandidate(Bitmap candidate,boolean owned){
        try{
            for(int rot=0;rot<4;rot++){
                Bitmap oriented=candidate;
                if(rot>0){Matrix m=new Matrix();m.postRotate(rot*90);oriented=Bitmap.createBitmap(candidate,0,0,candidate.getWidth(),candidate.getHeight(),m,true);}
                Result r=tryDecodeBitmap(oriented,false);
                if(r==null)r=tryDecodeBitmap(oriented,true);
                if(r==null&&Math.max(oriented.getWidth(),oriented.getHeight())<1500){
                    Bitmap up=Bitmap.createScaledBitmap(oriented,oriented.getWidth()*2,oriented.getHeight()*2,true);
                    r=tryDecodeBitmap(up,false);if(r==null)r=tryDecodeBitmap(up,true);if(up!=oriented)up.recycle();
                }
                if(oriented!=candidate)oriented.recycle();
                if(r!=null){if(owned&&candidate!=null&&!candidate.isRecycled())candidate.recycle();return r;}
            }
        }finally{if(owned&&candidate!=null&&!candidate.isRecycled())candidate.recycle();}
        return null;
    }
    Result tryDecodeBitmap(Bitmap bitmap,boolean enhance){
        int w=bitmap.getWidth(),h=bitmap.getHeight();if(w<40||h<40)return null;
        int[] pixels=new int[w*h];bitmap.getPixels(pixels,0,w,0,0,w,h);
        if(enhance){
            for(int i=0;i<pixels.length;i++){
                int color=pixels[i],r=(color>>16)&255,g=(color>>8)&255,b=color&255;
                int y=(int)(0.299*r+0.587*g+0.114*b);
                y=Math.max(0,Math.min(255,(int)((y-128)*1.65+128)));
                pixels[i]=0xff000000|(y<<16)|(y<<8)|y;
            }
        }
        RGBLuminanceSource luminance=new RGBLuminanceSource(w,h,pixels);
        EnumMap<DecodeHintType,Object> hints=new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.POSSIBLE_FORMATS,Arrays.asList(BarcodeFormat.values()));
        hints.put(DecodeHintType.TRY_HARDER,Boolean.TRUE);
        hints.put(DecodeHintType.ALSO_INVERTED,Boolean.TRUE);
        for(int pass=0;pass<4;pass++){
            LuminanceSource src=(pass==1||pass==3)?luminance.invert():luminance;
            Binarizer bin=(pass<2)?new HybridBinarizer(src):new GlobalHistogramBinarizer(src);
            try{MultiFormatReader reader=new MultiFormatReader();reader.setHints(hints);return reader.decodeWithState(new BinaryBitmap(bin));}
            catch(NotFoundException e){}
        }
        return null;
    }
    String displayName(Uri u){String n="QR";try(Cursor c=getContentResolver().query(u,null,null,null,null)){if(c!=null&&c.moveToFirst()){int x=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(x>=0)n=c.getString(x);}}catch(Exception e){}return n;}
    interface ScanProgress { void update(String message); }
    static class ScanItem {String name,value,format,folder; ScanItem(String n,String v,String f,String p){name=n;value=v;format=f;folder=p;}}
    static class ScanReport {int total=0,processed=0,success=0,failed=0,codes=0;ArrayList<String> failures=new ArrayList<>();ArrayList<ScanItem> pending=new ArrayList<>();}
    String scanReason(Exception e){String m=e==null?"":e.getMessage();if(e instanceof SecurityException)return "مجوز دسترسی به فایل صادر نشد";if(m==null||m.trim().isEmpty())return "خطای ناشناخته هنگام خواندن تصویر";if(m.contains("کدی پیدا نشد"))return "هیچ QR یا بارکدی در تصویر پیدا نشد";if(m.contains("قابل خواندن نیست"))return "فایل تصویر خراب یا غیرقابل‌خواندن است";if(m.contains("NoSuchFile")||m.contains("not found"))return "فایل پیدا نشد یا جابه‌جا شده است";return m;}
    ScanReport scanOneImage(Uri uri,String folder,ScanReport report){
        String name=displayName(uri);if(name==null||name.trim().isEmpty())name="فایل بدون نام";
        try{
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            try(InputStream probe=getContentResolver().openInputStream(uri)){if(probe==null)throw new Exception("فایل قابل دسترسی نیست");BitmapFactory.decodeStream(probe,null,bounds);}
            if(bounds.outWidth<=0||bounds.outHeight<=0)throw new Exception("فایل تصویر خراب یا غیرقابل‌خواندن است");
            int sample=1;while(Math.max(bounds.outWidth/sample,bounds.outHeight/sample)>3600)sample*=2;
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=sample;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
            Bitmap bitmap;try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new Exception("فایل قابل دسترسی نیست");bitmap=BitmapFactory.decodeStream(in,null,opts);}
            if(bitmap==null)throw new Exception("تصویر قابل خواندن نیست");
            Result[] results;try{results=decodeResultsFromImage(bitmap);}finally{if(!bitmap.isRecycled())bitmap.recycle();}
            if(results==null||results.length==0)throw new Exception("کدی پیدا نشد");
            String base=name;if(base.lastIndexOf('.')>0)base=base.substring(0,base.lastIndexOf('.'));
            int added=0;for(int k=0;k<results.length;k++){String itemName=results.length==1?base:base+" ("+(k+1)+")";String fmt=results[k].getBarcodeFormat().name();report.pending.add(new ScanItem(itemName,results[k].getText(),fmt,folder));added++;}
            report.success++;report.codes+=added;
        }catch(OutOfMemoryError e){System.gc();report.failed++;report.failures.add(name+" — حافظه کافی برای پردازش تصویر وجود نداشت");}
        catch(Exception e){report.failed++;report.failures.add(name+" — "+scanReason(e));}
        report.processed++;return report;
    }
    void importTree(Uri tree){
        String rootName=displayName(DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree)));if(rootName==null||rootName.isEmpty())rootName="پوشه واردشده";
        final String folderName=rootName,rootId=DocumentsContract.getTreeDocumentId(tree);
        confirmChange("تأیید ورود پوشه","فایل‌های تصویری پوشه «"+folderName+"» اسکن و کدهای پیدا‌شده به آرشیو اضافه شوند؟",()->{
            try{getContentResolver().takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception e){}
            ProgressDialog pd=new ProgressDialog(this);pd.setTitle("ورود پوشه");pd.setMessage("در حال شمارش فایل‌ها…");pd.setCancelable(false);pd.show();
            new AsyncTask<Void,String,ScanReport>(){
                protected ScanReport doInBackground(Void...v){ScanReport report=new ScanReport();db.addFolder(folderName);walkWithReport(tree,rootId,folderName,report,message->publishProgress(message));return report;}
                protected void onProgressUpdate(String...s){if(pd.isShowing())pd.setMessage(s[0]);}
                protected void onPostExecute(ScanReport report){if(pd.isShowing())pd.dismiss();refresh();showScanReport(report,"گزارش اسکن پوشه");}
            }.execute();
        });
    }
    void walkWithReport(Uri tree,String docId,String parent,ScanReport report,ScanProgress progress){
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,docId);
        try(Cursor c=getContentResolver().query(children,new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE},null,null,null)){
            if(c==null)throw new Exception("فهرست فایل‌های این پوشه قابل خواندن نیست");
            while(c.moveToNext()){
                String id=c.getString(0),name=c.getString(1),mime=c.getString(2);
                if(DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)){String child=parent.isEmpty()?name:parent+"/"+name;db.addFolder(child);walkWithReport(tree,id,child,report,progress);}
                else if(mime!=null&&mime.startsWith("image/")){
                    Uri u=DocumentsContract.buildDocumentUriUsingTree(tree,id);report.total++;
                    progress.update("در حال اسکن "+report.processed+" فایل\nموفق: "+report.success+"  |  ناموفق: "+report.failed+"\nفایل فعلی: "+(name==null?"بدون نام":name));
                    scanOneImage(u,parent,report);
                    progress.update("پیشرفت: "+report.processed+" فایل\nموفق: "+report.success+"  |  ناموفق: "+report.failed);
                }
            }
        }catch(Exception e){report.failures.add(parent+" — خطا در فهرست‌کردن پوشه: "+scanReason(e));}
    }
    void showScanReport(ScanReport r,String title){
        String summary="کل فایل‌های تصویری: "+r.total+"\\nبررسی‌شده: "+r.processed+"\\nدارای کد: "+r.success+"\\nناموفق: "+r.failed+"\\nتعداد کدهای شناسایی‌شده: "+r.codes;
        LinearLayout content=new LinearLayout(this);content.setOrientation(1);content.setPadding(18,12,18,12);
        TextView heading=label(summary,15,ink);heading.setPadding(0,8,0,14);content.addView(heading);
        ArrayList<android.widget.CheckBox> choices=new ArrayList<>();
        if(!r.pending.isEmpty()){
            TextView sub=label("کدهای پیدا‌شده — موارد دلخواه را برای ذخیره انتخاب کن:",14,accentSoft);sub.setPadding(0,8,0,10);content.addView(sub);
            for(int i=0;i<r.pending.size();i++){
                ScanItem item=r.pending.get(i);
                LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(12,10,12,10);card.setBackground(rounded(panel2,12));
                android.widget.CheckBox check=new android.widget.CheckBox(this);check.setText((i+1)+". "+item.name+"  ·  "+formatTitle(item.format));check.setTextColor(ink);check.setTextSize(14);check.setButtonTintList(android.content.res.ColorStateList.valueOf(cyan));check.setChecked(true);choices.add(check);card.addView(check);
                TextView value=label(item.value,13,ink);value.setPadding(8,4,8,4);card.addView(value);
                content.addView(card);View gap=new View(this);content.addView(gap,new LinearLayout.LayoutParams(1,dp(8)));
            }
        }
        if(!r.failures.isEmpty()){TextView failTitle=label("جزئیات فایل‌های ناموفق:",14,0xffffa66b);failTitle.setPadding(0,10,0,6);content.addView(failTitle);for(String failure:r.failures){TextView item=label("• "+failure,12,ink);item.setPadding(0,5,0,5);content.addView(item);}}
        ScrollView scroll=new ScrollView(this);scroll.addView(content);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(scroll).setNegativeButton("انصراف",null).setPositiveButton(r.pending.isEmpty()?"باشه":"تأیید و ذخیره",null).create();
        dialog.setOnShowListener(v->{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(btn->{
            if(r.pending.isEmpty()){dialog.dismiss();return;}
            int added=0;
            for(int i=0;i<r.pending.size();i++)if(choices.get(i).isChecked()){
                ScanItem item=r.pending.get(i);
                long id=db.add(item.name,item.value,item.folder,item.format);saveCodeImage(id,item.value,item.format);added++;
            }
            if(added==0){toast("هیچ کدی برای ذخیره انتخاب نشده است");return;}
            dialog.dismiss();refresh();toast(added+" کد به‌صورت جداگانه ذخیره شد");
        });});
        dialog.show();
    }
    String normalizePersianSort(String value){return value==null?"":value.replace('ي','ی').replace('ك','ک').replace('ۀ','ه').replace('ة','ه').trim();}
    void refresh(){
        if(list==null)return;if(isBankFolder(currentFolder)){db.ensureBankFolderDefaults(currentFolder);db.ensureQcBankHardwareCatalog(currentFolder);}list.removeAllViews();
        if(!currentFolder.isEmpty()){LinearLayout scanRow=new LinearLayout(this);scanRow.setGravity(Gravity.CENTER);scanRow.setOrientation(0);scanRow.setPadding(14,12,14,12);scanRow.setBackground(rounded(hero1,16));LinearLayout.LayoutParams scanRowParams=new LinearLayout.LayoutParams(-1,-2);scanRowParams.bottomMargin=8;list.addView(scanRow,scanRowParams);TextView scanIcon=label("▣",22,cyan);scanIcon.setGravity(Gravity.CENTER);scanRow.addView(scanIcon,new LinearLayout.LayoutParams(dp(42),dp(42)));LinearLayout scanText=new LinearLayout(this);scanText.setOrientation(1);TextView scanTitle=label("اسکن QR و بارکد",15,ink);scanTitle.setTypeface(uiBold);TextView scanHint=label("افزودن مستقیم به پوشهٔ «"+currentFolder+"»",11,muted);scanText.addView(scanTitle);scanText.addView(scanHint);scanRow.addView(scanText,new LinearLayout.LayoutParams(0,-2,1));scanRow.setOnClickListener(v->startFolderScan());}
        LinearLayout bulk=new LinearLayout(this);bulk.setGravity(Gravity.CENTER_VERTICAL);bulk.setOrientation(0);
        Button all=small("انتخاب همه");all.setOnClickListener(v->{Cursor x=db.search(search==null?"":search.getText().toString());while(x.moveToNext())selectedIds.add(x.getLong(0));x.close();refresh();});compactAction(bulk,all);
        Button none=small("لغو انتخاب");none.setOnClickListener(v->{selectedIds.clear();refresh();});compactAction(bulk,none);
        Button delMany=small("حذف انتخاب‌شده‌ها");delMany.setOnClickListener(v->{if(selectedIds.isEmpty()){toast("موردی انتخاب نشده");return;}confirmChange("تأیید نهایی حذف گروهی",selectedIds.size()+" مورد انتخاب‌شده حذف شوند؟",()->{for(Long id:new HashSet<>(selectedIds))deleteQrImage(id);db.deleteMany(selectedIds);selectedIds.clear();refresh();});});compactAction(bulk,delMany);LinearLayout.LayoutParams actionRowParams=new LinearLayout.LayoutParams(-1,-2);actionRowParams.bottomMargin=4;list.addView(bulk,actionRowParams);
        LinearLayout marksRow=new LinearLayout(this);marksRow.setGravity(Gravity.CENTER_VERTICAL);marksRow.setOrientation(0);
        Button markSelected=small("نشان‌دار کردن انتخاب‌شده‌ها");markSelected.setOnClickListener(v->{if(selectedIds.isEmpty()){toast("موردی انتخاب نشده");return;}confirmChange("تأیید نشان‌دار کردن",selectedIds.size()+" مورد نشان‌دار شوند؟",()->{for(Long id:new HashSet<>(selectedIds))db.setMarked(id,true);refresh();toast("موارد انتخاب‌شده نشان‌دار شدند");});});compactAction(marksRow,markSelected);
        Button unmarkSelected=small("لغو نشان انتخاب‌شده‌ها");unmarkSelected.setOnClickListener(v->{if(selectedIds.isEmpty()){toast("موردی انتخاب نشده");return;}confirmChange("تأیید برداشتن نشان","نشان "+selectedIds.size()+" مورد برداشته شود؟",()->{for(Long id:new HashSet<>(selectedIds))db.setMarked(id,false);refresh();toast("نشان موارد انتخاب‌شده برداشته شد");});});compactAction(marksRow,unmarkSelected);LinearLayout.LayoutParams markRowParams=new LinearLayout.LayoutParams(-1,-2);markRowParams.bottomMargin=7;list.addView(marksRow,markRowParams);
        if(!currentFolder.isEmpty()){LinearLayout nav=new LinearLayout(this);nav.setGravity(Gravity.CENTER_VERTICAL);TextView where=label("📂  "+currentFolder+"   ‹ بستن پوشه",13,cyan);where.setPadding(10,9,10,9);where.setBackground(rounded(panel2,12));where.setOnClickListener(v->{currentFolder=parentFolder(currentFolder);refresh();});nav.addView(where,new LinearLayout.LayoutParams(-1,-2));list.addView(nav);}
        
        LinearLayout folderBar=new LinearLayout(this);folderBar.setGravity(Gravity.CENTER_VERTICAL);folderBar.setOrientation(0);Button makeFolder=small("＋ ساخت پوشه");makeFolder.setOnClickListener(v->createRootFolder());compactAction(folderBar,makeFolder);Button subFolder=small("＋ زیرپوشه جدید");subFolder.setOnClickListener(v->createSubFolder());compactAction(folderBar,subFolder);LinearLayout.LayoutParams folderBarParams=new LinearLayout.LayoutParams(-1,-2);folderBarParams.bottomMargin=6;list.addView(folderBar,folderBarParams);
        Cursor fc=db.folders();while(fc.moveToNext()){String fp=fc.getString(0);if(!parentFolder(fp).equals(currentFolder))continue;String shortName=fp.substring(fp.lastIndexOf('/')+1);LinearLayout fr=new LinearLayout(this);fr.setPadding(12,7,12,7);fr.setGravity(Gravity.CENTER_VERTICAL);fr.setBackground(rounded(panel2,14));LinearLayout.LayoutParams fpp=new LinearLayout.LayoutParams(-1,-2);fpp.bottomMargin=6;list.addView(fr,fpp);fr.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);Button fd=small("حذف");fd.setTextColor(0xffff7777);fd.setGravity(Gravity.CENTER);fd.setOnClickListener(v->deleteFolder(fp));fr.addView(fd,new LinearLayout.LayoutParams(0,-2,1));Button sf=small("اشتراک");sf.setGravity(Gravity.CENTER);sf.setOnClickListener(v->showFolderExportSelection(fp));fr.addView(sf,new LinearLayout.LayoutParams(0,-2,1));Button rn=small("تغییر نام");rn.setGravity(Gravity.CENTER);rn.setOnClickListener(v->renameFolder(fp));fr.addView(rn,new LinearLayout.LayoutParams(0,-2,1));TextView ft=label("📁  "+shortName,14,cyan);ft.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);ft.setTextDirection(View.TEXT_DIRECTION_RTL);fr.addView(ft,new LinearLayout.LayoutParams(0,-2,1));fr.setOnClickListener(v->{currentFolder=fp;refresh();});}fc.close();
        if(isBankFolder(currentFolder)){
            LinearLayout bankHead=new LinearLayout(this);bankHead.setGravity(Gravity.CENTER_VERTICAL);
            TextView bankTitle=label("قالب آماده بانک · برای هر قطعه کد اسکن کن",13,cyan);bankHead.addView(bankTitle,new LinearLayout.LayoutParams(0,-2,1));
            Button addBankItem=small("＋ افزودن عنوان");addBankItem.setOnClickListener(v->addBankTemplateDialog());bankHead.addView(addBankItem);
            if(!"بانک".equals(currentFolder)){Button duplicateBank=small("⧉ تکثیر قالب");duplicateBank.setOnClickListener(v->duplicateBankFolder(currentFolder));bankHead.addView(duplicateBank);}
            if("بانک".equals(currentFolder)){Button addBankFolder=small("＋ بانک جدید");addBankFolder.setOnClickListener(v->createNamedBankFolder());bankHead.addView(addBankFolder);}
            list.addView(bankHead);
            EditText templateSearch=new EditText(this);
            templateSearch.setSingleLine(true);
            templateSearch.setTextSize(14);
            templateSearch.setTextColor(ink);
            templateSearch.setHintTextColor(muted);
            templateSearch.setHint("⌕  جست‌وجو در قطعات این فهرست");
            templateSearch.setText(bankTemplateQuery);
            templateSearch.setPadding(14,10,14,10);
            templateSearch.setBackground(rounded(panel2,14));
            LinearLayout.LayoutParams templateSearchParams=new LinearLayout.LayoutParams(-1,dp(48));
            templateSearchParams.topMargin=8;templateSearchParams.bottomMargin=8;
            list.addView(templateSearch,templateSearchParams);
            LinearLayout templateItems=new LinearLayout(this);templateItems.setOrientation(1);list.addView(templateItems);
            TextView noTemplateMatch=label("موردی با این عبارت پیدا نشد.",12,muted);
            noTemplateMatch.setPadding(8,8,8,12);noTemplateMatch.setVisibility(View.GONE);templateItems.addView(noTemplateMatch);
            templateSearch.addTextChangedListener(new TextWatcher(){
                public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                public void onTextChanged(CharSequence s,int start,int before,int count){
                    bankTemplateQuery=s==null?"":s.toString();
                    String q=normalizePersianSort(bankTemplateQuery).toLowerCase(java.util.Locale.ROOT);
                    int visible=0;
                    for(int i=1;i<templateItems.getChildCount();i++){
                        View row=templateItems.getChildAt(i);
                        String name=normalizePersianSort(String.valueOf(row.getTag())).toLowerCase(java.util.Locale.ROOT);
                        boolean match=q.isEmpty()||name.contains(q);
                        row.setVisibility(match?View.VISIBLE:View.GONE);
                        if(match)visible++;
                    }
                    noTemplateMatch.setVisibility(visible==0?View.VISIBLE:View.GONE);
                }
                public void afterTextChanged(Editable e){}
            });
            Cursor bt=db.bankTemplates(currentFolder);
            ArrayList<android.util.Pair<Long,String>> sortedTemplates=new ArrayList<>();
            while(bt.moveToNext())sortedTemplates.add(new android.util.Pair<>(bt.getLong(0),bt.getString(1)));
            bt.close();
            java.text.Collator faCollator=java.text.Collator.getInstance(new java.util.Locale("fa","IR"));
            faCollator.setStrength(java.text.Collator.PRIMARY);
            Collections.sort(sortedTemplates,(a,b)->faCollator.compare(normalizePersianSort(a.second),normalizePersianSort(b.second)));
            for(android.util.Pair<Long,String> template:sortedTemplates){
                long templateId=template.first;String templateName=template.second;
                LinearLayout item=new LinearLayout(this);item.setGravity(Gravity.CENTER_VERTICAL);item.setPadding(10,7,10,7);item.setBackground(rounded(panel2,12));item.setTag(templateName);
                LinearLayout.LayoutParams itemParams=new LinearLayout.LayoutParams(-1,-2);itemParams.bottomMargin=5;templateItems.addView(item,itemParams);
                TextView itemName=label("▢  "+templateName,13,ink);item.addView(itemName,new LinearLayout.LayoutParams(0,-2,1));
                Button scanItem=small("اسکن");scanItem.setTextColor(cyan);scanItem.setOnClickListener(v->scanBankTemplate(templateId,templateName));item.addView(scanItem);
                Button manualItem=small("ورود دستی");manualItem.setOnClickListener(v->manualBankTemplate(templateId,templateName));item.addView(manualItem);
                Button editItem=small("ویرایش عنوان");editItem.setOnClickListener(v->editBankTemplate(templateId,templateName));item.addView(editItem);
                Button removeItem=small("×");removeItem.setTextColor(0xffff7777);removeItem.setOnClickListener(v->confirmChange("تأیید حذف عنوان","عنوان «"+templateName+"» از فهرست آماده حذف شود؟",()->{db.deleteBankTemplate(templateId);refresh();}));item.addView(removeItem);
            }
            if(db.bankTemplateCount(currentFolder)==0){TextView emptyBank=label("همهٔ موارد آماده اسکن شده یا حذف شده‌اند. می‌توانی عنوان جدید اضافه کنی.",12,muted);emptyBank.setPadding(8,8,8,12);list.addView(emptyBank);}
        }
        Cursor c=db.search(search==null?"":search.getText().toString());
        if(c.getCount()==0 && db.folderCount()==0){TextView empty=label("هنوز کدی ذخیره نشده است.\nبرای شروع، QR را اسکن یا از تصویر وارد کن.",14,muted);empty.setGravity(Gravity.CENTER);empty.setPadding(18,30,18,30);empty.setBackground(rounded(panel,18));list.addView(empty);}
        while(c.moveToNext()){
            long id=c.getLong(0);String name=c.getString(1),value=c.getString(2),folder=c.getString(3);int marked=c.getInt(4);String format=c.getString(5),description=c.getString(6);if(!folder.equals(currentFolder))continue;ensureCodeImage(id,value,format);
            LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(10,3,10,3);card.setBackground(outlined(panel,0xff55c99a,18));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.leftMargin=12;lp.rightMargin=12;lp.bottomMargin=10;list.addView(card,lp);
            CheckBox chosen=new CheckBox(this);chosen.setMinHeight(32);chosen.setPadding(0,0,0,0);chosen.setText("انتخاب");chosen.setTextColor(muted);chosen.setChecked(selectedIds.contains(id));chosen.setOnCheckedChangeListener((v,checked)->{if(checked)selectedIds.add(id);else selectedIds.remove(id);});card.addView(chosen);
            ImageView qrPreview=new ImageView(this);qrPreview.setAdjustViewBounds(true);qrPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);LinearLayout.LayoutParams qrp=new LinearLayout.LayoutParams(120,120);qrp.gravity=Gravity.CENTER;qrp.bottomMargin=0;card.addView(qrPreview,qrp);File qrFile=qrImageFile(id);Bitmap preview=BitmapFactory.decodeFile(qrFile.getAbsolutePath());if(preview!=null)qrPreview.setImageBitmap(preview);qrPreview.setOnClickListener(v->showCodeImage(id,value,format));
            TextView mainTitle=label(value,15,ink);mainTitle.setTypeface(null,1);mainTitle.setMaxLines(4);mainTitle.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("محتوای QR").setMessage(value).setPositiveButton("بستن",null).show());card.addView(mainTitle);
            TextView nm=label("نام: "+name+"  ·  "+formatTitle(format),11,muted);nm.setPadding(0,5,0,3);card.addView(nm);if(description!=null&&!description.trim().isEmpty()){TextView ds=label("توضیحات: "+description,11,muted);ds.setPadding(0,0,0,5);card.addView(ds);}
            if(!folder.isEmpty())card.addView(label("پوشه: "+folder,11,cyan));
            LinearLayout actionsGrid=new LinearLayout(this);actionsGrid.setOrientation(1);actionsGrid.setPadding(0,2,0,0);
            Button rename=small("تغییر نام");rename.setOnClickListener(v->renameQr(id,name));addCardAction(actionsGrid,rename,0);
            Button mark=small(marked==1?"برداشتن نشان":"نشان‌دار کردن");mark.setOnClickListener(v->confirmChange("تأیید تغییر نشان",marked==1?"نشان این کد برداشته شود؟":"این کد نشان‌دار شود؟",()->{db.setMarked(id,marked!=1);refresh();}));addCardAction(actionsGrid,mark,1);
            Button exportImage=small("خروجی PNG");exportImage.setOnClickListener(v->chooseQrImageExport(id,name));addCardAction(actionsGrid,exportImage,2);
            Button copy=small("کپی");copy.setOnClickListener(v->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("QR",value));toast("کپی شد");});addCardAction(actionsGrid,copy,3);
            Button shareCodeFile=small("اشتراک تصویر");shareCodeFile.setOnClickListener(v->shareQrImage(id,name));addCardAction(actionsGrid,shareCodeFile,0);
            Button edit=small("ویرایش کامل");edit.setOnClickListener(v->editRecord(id,name,description,value,format));addCardAction(actionsGrid,edit,1);
            Button rep=small("جایگزینی");rep.setOnClickListener(v->editRecord(id,name,description,value,format));addCardAction(actionsGrid,rep,2);
            Button history=small("نسخه‌ها");history.setOnClickListener(v->showJournal(id));addCardAction(actionsGrid,history,3);
            Button descriptionEdit=small(description==null||description.trim().isEmpty()?"＋ توضیحات":"ویرایش توضیحات");descriptionEdit.setOnClickListener(v->editDescription(id,name,description,value,format));addCardAction(actionsGrid,descriptionEdit,0);
            if(!folder.isEmpty()){Button rf=small("تغییرنام پوشه");rf.setOnClickListener(v->renameFolder(folder));addCardAction(actionsGrid,rf,1);}
            Button del=small("حذف");del.setOnClickListener(v->confirmChange("تأیید نهایی حذف","این QR به‌طور کامل حذف شود؟",()->{deleteQrImage(id);db.delete(id);refresh();}));addCardAction(actionsGrid,del,2);
            card.addView(actionsGrid);
        }c.close();
        scheduleAutoBackup();
    }
    void addCardAction(LinearLayout grid,Button button,int column){
        LinearLayout row;
        if(column==0){row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setOrientation(0);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,34);rp.topMargin=2;grid.addView(row,rp);}
        else {row=(LinearLayout)grid.getChildAt(grid.getChildCount()-1);}
        button.setTextSize(9);button.setMaxLines(1);button.setEllipsize(android.text.TextUtils.TruncateAt.END);button.setAllCaps(false);button.setPadding(1,0,1,0);button.setGravity(Gravity.CENTER);button.setMinWidth(0);button.setMinHeight(0);button.setBackground(outlined(panel2,outline,10));
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,32,1);bp.leftMargin=2;bp.rightMargin=2;row.addView(button,bp);
    }
    void compactAction(LinearLayout row,Button button){button.setTextSize(9);button.setMaxLines(1);button.setEllipsize(android.text.TextUtils.TruncateAt.END);button.setAllCaps(false);button.setPadding(1,0,1,0);button.setGravity(Gravity.CENTER);button.setMinWidth(0);button.setMinHeight(0);button.setBackground(outlined(panel2,outline,11));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,34,1);p.leftMargin=3;p.rightMargin=3;row.addView(button,p);}
    void deleteFolder(String path){confirmChange("تأیید نهایی حذف پوشه","پوشه «"+path+"» به‌همراه تمام QRها، بارکدها و زیرپوشه‌های داخل آن حذف شود؟ این کار قابل بازگشت نیست.",()->{Cursor records=db.folderRecords(path);while(records.moveToNext()){long id=records.getLong(0);deleteQrImage(id);db.delete(id);}records.close();db.deleteFolderTree(path);if(currentFolder.equals(path)||currentFolder.startsWith(path+"/"))currentFolder=parentFolder(path);refresh();toast("پوشه و محتوای آن حذف شد");});}
    void scanBankTemplate(long templateId,String templateName){
        pendingRecordId=-2;pendingRecordName=templateName;pendingRecordDescription="";pendingRecordFormat="";pendingBankTemplateId=templateId;startScan();
    }
    void addBankTemplateDialog(){
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("نام قطعه یا دستگاه");
        new AlertDialog.Builder(this).setTitle("افزودن عنوان به "+currentFolder).setView(name).setNegativeButton("انصراف",null).setPositiveButton("افزودن",(d,w)->{
            String n=name.getText().toString().trim();if(n.isEmpty()){toast("عنوان را وارد کن");return;}
            confirmChange("تأیید افزودن عنوان","عنوان «"+n+"» به فهرست "+currentFolder+" اضافه شود؟",()->{if(db.addBankTemplate(currentFolder,n)){refresh();toast("عنوان اضافه شد");}else toast("این عنوان از قبل وجود دارد");});
        }).show();
    }
    void editBankTemplate(long id,String oldName){
        EditText name=new EditText(this);name.setSingleLine(true);name.setText(oldName);
        new AlertDialog.Builder(this).setTitle("ویرایش عنوان قطعه").setView(name).setNegativeButton("انصراف",null).setPositiveButton("ذخیره",(d,w)->{String n=name.getText().toString().trim();if(n.isEmpty()){toast("عنوان خالی است");return;}confirmChange("تأیید ویرایش عنوان","نام «"+oldName+"» به «"+n+"» تغییر کند؟",()->{if(db.renameBankTemplate(id,n)){refresh();toast("عنوان ویرایش شد");}else toast("عنوان تکراری است");});}).show();
    }
    void manualBankTemplate(long templateId,String templateName){
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(10,4,10,4);
        EditText value=new EditText(this);value.setHint("محتوای QR یا بارکد را دستی وارد کن");value.setMinLines(2);value.setGravity(Gravity.TOP|Gravity.RIGHT);box.addView(value);
        String[] names={"QR Code","Code 128","Code 39","EAN-13","EAN-8","UPC-A","UPC-E","ITF","Codabar","PDF417","Data Matrix","Aztec"};
        String[] formats={"QR_CODE","CODE_128","CODE_39","EAN_13","EAN_8","UPC_A","UPC_E","ITF","CODABAR","PDF_417","DATA_MATRIX","AZTEC"};
        Spinner spinner=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);spinner.setAdapter(adapter);box.addView(spinner);
        new AlertDialog.Builder(this).setTitle("ورود دستی · "+templateName).setView(box).setNegativeButton("انصراف",null).setPositiveButton("ذخیره کد",(d,w)->{
            String v=value.getText().toString().trim();if(v.isEmpty()){toast("محتوای کد را وارد کن");return;}
            String fmt=formats[spinner.getSelectedItemPosition()];confirmChange("تأیید ثبت دستی","کد واردشده برای «"+templateName+"» ثبت شود و از فهرست آماده برداشته شود؟",()->{long id=db.add(templateName,v,"",currentFolder,fmt);saveCodeImage(id,v,fmt);db.deleteBankTemplate(templateId);refresh();toast("کد دستی ذخیره شد");});
        }).show();
    }
    void duplicateBankFolder(String sourceFolder){
        EditText suffix=new EditText(this);suffix.setSingleLine(true);suffix.setHint("مثلاً بانک صادرات یا بانک مسکن");
        new AlertDialog.Builder(this).setTitle("تکثیر قالب بانک").setMessage("فهرست عنوان‌های آماده و تمام QRهای ثبت‌شدهٔ پوشه «"+sourceFolder+"» در یک پوشهٔ مستقل کپی می‌شوند. پوشهٔ اصلی دست‌نخورده می‌ماند.").setView(suffix).setNegativeButton("انصراف",null).setPositiveButton("تکثیر",(d,w)->{
            String name=suffix.getText().toString().trim();if(name.isEmpty()){toast("نام پوشهٔ جدید را وارد کن");return;}
            String destination=name.startsWith("بانک")?name:"بانک "+name;
            if(destination.equals(sourceFolder)){toast("نام پوشهٔ جدید باید متفاوت باشد");return;}
            confirmChange("تأیید تکثیر قالب","یک کپی مستقل از فهرست آمادهٔ «"+sourceFolder+"» با نام «"+destination+"» ساخته شود؟",()->{
                int copied=db.duplicateBankTemplateFolder(sourceFolder,destination);
                if(copied<0){toast("این نام پوشه از قبل وجود دارد");return;}
                if(copied==0){toast("قالب مبدأ عنوانی برای تکثیر ندارد");return;}
                currentFolder=destination;refresh();toast(copied+" مورد (عنوان و QR) با موفقیت تکثیر شد");ensureAllQrImages();
            });
        }).show();
    }
    void createNamedBankFolder(){
        EditText suffix=new EditText(this);suffix.setSingleLine(true);suffix.setHint("مثلاً ملی، صادرات، مسکن…");
        new AlertDialog.Builder(this).setTitle("ساخت پوشه بانک").setMessage("ابتدای نام پوشه همیشه «بانک» خواهد بود.").setView(suffix).setNegativeButton("انصراف",null).setPositiveButton("ساخت پوشه",(d,w)->{
            String tail=suffix.getText().toString().trim();if(tail.isEmpty()){toast("ادامه نام را وارد کن");return;}
            String folder="بانک "+tail;confirmChange("تأیید ساخت پوشه","پوشه «"+folder+"» همراه با فهرست قطعات آماده ساخته شود؟",()->{db.createBankFolder(folder);currentFolder=folder;refresh();toast("پوشه "+folder+" ساخته شد");});
        }).show();
    }
    void createFolder(){EditText e=new EditText(this);e.setSingleLine(true);e.setHint("نام پوشه");new AlertDialog.Builder(this).setTitle("ساخت پوشه").setView(e).setNegativeButton("انصراف",null).setPositiveButton("ادامه",(d,w)->{String n=e.getText().toString().trim();if(!n.isEmpty()){String p=currentFolder.isEmpty()?n:currentFolder+"/"+n;confirmChange("تأیید ساخت پوشه","پوشه «"+p+"» ساخته شود؟",()->{if(isBankFolder(p))db.createBankFolder(p);else db.addFolder(p);refresh();});}}).show();}
    void createRootFolder(){EditText e=new EditText(this);e.setSingleLine(true);e.setHint("نام پوشه اصلی");new AlertDialog.Builder(this).setTitle("ساخت پوشه").setView(e).setNegativeButton("انصراف",null).setPositiveButton("ادامه",(d,w)->{String n=e.getText().toString().trim();if(n.isEmpty()){toast("نام پوشه را وارد کن");return;}confirmChange("تأیید ساخت پوشه","پوشه اصلی «"+n+"» ساخته شود؟",()->{if(isBankFolder(n))db.createBankFolder(n);else db.addFolder(n);currentFolder="";refresh();toast("پوشه "+n+" ساخته شد");});}).show();}
    void createSubFolder(){createFolder();}
    boolean isBankFolder(String path){if(path==null||path.isEmpty())return false;int i=path.lastIndexOf('/');String name=i<0?path:path.substring(i+1);return name.startsWith("بانک");}
    String parentFolder(String path){int i=path.lastIndexOf('/');return i<0?"":path.substring(0,i);}
    void renameQr(long id,String old){editRecord(id,old,"","","QR_CODE");}
    void editDescription(long id,String name,String oldDescription,String value,String format){
        EditText field=new EditText(this);field.setHint("توضیحات اختصاصی این فایل را بنویس…");field.setMinLines(3);field.setGravity(Gravity.TOP|Gravity.RIGHT);field.setText(oldDescription==null?"":oldDescription);
        new AlertDialog.Builder(this).setTitle("توضیحات فایل · "+name).setView(field).setNegativeButton("انصراف",null).setPositiveButton("ادامه",(d,w)->{String desc=field.getText().toString().trim();confirmChange("تأیید ذخیره توضیحات","توضیحات این فایل ذخیره یا ویرایش شود؟",()->{db.updateRecord(id,name,desc,value,format,"EDIT");refresh();toast("توضیحات ذخیره شد");});}).show();
    }
    void editRecord(long id,String oldName,String oldDescription,String oldValue,String oldFormat){
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(12,4,12,4);
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("نام کد");name.setText(oldName==null?"":oldName);box.addView(name);
        EditText description=new EditText(this);description.setHint("توضیحات دلخواه");description.setMinLines(2);description.setGravity(Gravity.TOP|Gravity.RIGHT);description.setText(oldDescription==null?"":oldDescription);box.addView(description);
        EditText value=new EditText(this);value.setHint("محتوای کد (قابل ویرایش دستی)");value.setMinLines(2);value.setGravity(Gravity.TOP|Gravity.RIGHT);value.setText(oldValue==null?"":oldValue);box.addView(value);
        String[] formatNames={"QR Code","Code 128","Code 39","EAN-13","EAN-8","UPC-A","UPC-E","ITF","Codabar","PDF417","Data Matrix","Aztec"};
        String[] formats={"QR_CODE","CODE_128","CODE_39","EAN_13","EAN_8","UPC_A","UPC_E","ITF","CODABAR","PDF_417","DATA_MATRIX","AZTEC"};
        int selected=0;for(int i=0;i<formats.length;i++)if(formats[i].equals(oldFormat)){selected=i;break;}
        TextView formatLabel=label("نوع کد خروجی",12,cyan);formatLabel.setPadding(0,10,0,3);box.addView(formatLabel);
        Spinner formatSpinner=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,formatNames);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);formatSpinner.setAdapter(adapter);formatSpinner.setSelection(selected);box.addView(formatSpinner);
        final AlertDialog dialog=new AlertDialog.Builder(this).setTitle(id<0?"افزودن کد":"ویرایش / جایگزینی کد").setView(box).setNegativeButton("بستن",null).setNeutralButton("ذخیره تغییرات",null).setPositiveButton("اسکن با دوربین",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(w->{
            String n=name.getText().toString().trim(),desc=description.getText().toString().trim(),val=value.getText().toString().trim(),fmt=formats[formatSpinner.getSelectedItemPosition()];
            if(n.isEmpty()){toast("نام کد را وارد کن");return;}if(val.isEmpty()){toast("محتوای کد را وارد کن یا از دوربین/گالری بگیر");return;}
            if(id<0){
                Cursor duplicates=db.findDuplicateCodes(val,fmt,-1);
                if(duplicates.moveToFirst()){
                    long duplicateId=duplicates.getLong(0);String duplicateName=duplicates.getString(1),duplicateFolder=duplicates.getString(2);
                    StringBuilder locations=new StringBuilder("این کد قبلاً در مسیرهای زیر ذخیره شده است:\n");
                    int count=0;
                    do{count++;locations.append("• ").append(duplicates.getString(1)).append(" — ").append(duplicates.getString(2).isEmpty()?"ریشه":duplicates.getString(2)).append('\n');}while(duplicates.moveToNext());
                    duplicates.close();
                    String target=currentFolder==null||currentFolder.isEmpty()?"ریشه":currentFolder;
                    new AlertDialog.Builder(this).setTitle("QR تکراری پیدا شد")
                        .setMessage(locations+"\nمی‌خواهی رکورد اول («"+duplicateName+"» در "+(duplicateFolder.isEmpty()?"ریشه":duplicateFolder)+") به پوشه «"+target+"» منتقل و با اطلاعات جدید به‌روزرسانی شود؟\n\nتعداد موارد مشابه: "+count)
                        .setPositiveButton("انتقال و به‌روزرسانی",(a,b)->confirmChange("تأیید انتقال کد","رکورد موجود به پوشه «"+target+"» منتقل شود؟ شناسه، تصویر و سوابق آن حفظ می‌شوند.",()->{try{db.moveAndUpdateRecord(duplicateId,n,desc,val,fmt,currentFolder);saveCodeImage(duplicateId,val,fmt);dialog.dismiss();refresh();toast("رکورد قبلی با حفظ شناسه و سوابق منتقل شد");}catch(Exception e){toast("انتقال انجام نشد: "+e.getMessage());}}))
                        .setNeutralButton("ذخیره نسخه جداگانه",(a,b)->confirmChange("تأیید ذخیره جداگانه","یک نسخه مستقل از این کد نیز ذخیره شود؟",()->{try{long newId=db.add(n,val,desc,currentFolder,fmt);saveCodeImage(newId,val,fmt);dialog.dismiss();refresh();toast("نسخه جداگانه ذخیره شد");}catch(Exception e){toast("ذخیره انجام نشد: "+e.getMessage());}}))
                        .setNegativeButton("انصراف",null).show();
                    return;
                }
                duplicates.close();
            }
            confirmChange(id<0?"تأیید نهایی افزودن کد":"تأیید نهایی ویرایش کد",id<0?"کد جدید با نام «"+n+"» ذخیره شود؟":"تغییرات کد «"+oldName+"» ذخیره شود؟",()->{try{if(id<0){long newId=db.add(n,val,desc,currentFolder,fmt);saveCodeImage(newId,val,fmt);}else{db.updateRecord(id,n,desc,val,fmt,oldValue!=null&&oldValue.equals(val)?"EDIT":"REPLACE");saveCodeImage(id,val,fmt);}dialog.dismiss();refresh();toast("کد و نوع آن ذخیره شد");}catch(Exception e){toast("ذخیره انجام نشد: "+e.getMessage());}});
        }));
        dialog.setButton(AlertDialog.BUTTON_POSITIVE,"اسکن با دوربین",(d,w)->{});
        dialog.setButton(AlertDialog.BUTTON_NEGATIVE,"انتخاب از گالری",(d,w)->{});
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String n=name.getText().toString().trim();if(n.isEmpty()){toast("ابتدا نام کد را وارد کن");return;}
            pendingRecordId=id<0?-2:id;pendingRecordName=n;pendingRecordDescription=description.getText().toString().trim();pendingRecordFormat=formats[formatSpinner.getSelectedItemPosition()];
            dialog.dismiss();startScan();
        });
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{
            String n=name.getText().toString().trim();if(n.isEmpty()){toast("ابتدا نام کد را وارد کن");return;}
            pendingRecordId=id<0?-2:id;pendingRecordName=n;pendingRecordDescription=description.getText().toString().trim();pendingRecordFormat=formats[formatSpinner.getSelectedItemPosition()];
            dialog.dismiss();Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);pick.setType("image/*");pick.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(pick,15);
        });
    }
    void importImageForPending(Uri uri){ProgressDialog pd=new ProgressDialog(this);pd.setMessage("در حال خواندن کد از تصویر…");pd.setCancelable(false);pd.show();new AsyncTask<Void,Void,Result>(){protected Result doInBackground(Void...v){try{BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}int sample=1;while(Math.max(o.outWidth/sample,o.outHeight/sample)>3000)sample*=2;Bitmap b;try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.Options x=new BitmapFactory.Options();x.inSampleSize=sample;b=BitmapFactory.decodeStream(in,null,x);}if(b==null)return null;Result[] found=decodeResultsFromImage(b);b.recycle();return found.length>0?found[0]:null;}catch(Exception e){return null;}}protected void onPostExecute(Result found){if(pd.isShowing())pd.dismiss();if(found==null){pendingRecordId=-1;pendingRecordName="";pendingRecordDescription="";pendingRecordFormat="";pendingBankTemplateId=-1;toast("کدی در تصویر پیدا نشد");return;}acceptValue(found.getText(),found.getBarcodeFormat().name());}}.execute();
    }
    void renameFolder(String old){EditText e=new EditText(this);e.setSingleLine(true);e.setText(old.substring(old.lastIndexOf('/')+1));new AlertDialog.Builder(this).setTitle("تغییر نام پوشه").setView(e).setNegativeButton("انصراف",null).setPositiveButton("ادامه",(d,w)->{String n=e.getText().toString().trim();if(!n.isEmpty())confirmChange("تأیید تغییر نام پوشه","نام پوشه «"+old+"» به «"+n+"» تغییر کند؟",()->{db.renameFolder(old,n);refresh();});}).show();}
    void chooseManualFormat(){String[] names={"QR","Code 128","Code 39","EAN-13","EAN-8","UPC-A","UPC-E","ITF","Codabar","PDF417","Data Matrix","Aztec"};String[] codes={"QR_CODE","CODE_128","CODE_39","EAN_13","EAN_8","UPC_A","UPC_E","ITF","CODABAR","PDF_417","DATA_MATRIX","AZTEC"};new AlertDialog.Builder(this).setTitle("نوع کد برای ساخت").setItems(names,(d,w)->manualCodeDialog(codes[w])).show();}
    void manualQrDialog(){manualCodeDialog("QR_CODE");}
    void manualCodeDialog(String codeFormat){LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(8,4,8,4);EditText value=new EditText(this);value.setHint("متن، عدد، لینک یا شناسه برای تبدیل به QR");value.setMinLines(2);value.setGravity(Gravity.TOP|Gravity.RIGHT);box.addView(value);EditText name=new EditText(this);name.setSingleLine(true);name.setHint("توضیحات اختیاری زیر QR");box.addView(name);new AlertDialog.Builder(this).setTitle("ساخت دستی "+formatTitle(codeFormat)).setView(box).setNegativeButton("انصراف",null).setPositiveButton("ادامه",(d,w)->{String v=value.getText().toString().trim(),n=name.getText().toString().trim();if(v.isEmpty()){toast("محتوای کد را وارد کن");return;}if(n.isEmpty())n=formatTitle(codeFormat)+" دستی";String finalName=n,finalValue=v;confirmChange("تأیید نهایی ساخت کد","کد "+formatTitle(codeFormat)+" با نام «"+finalName+"» ساخته و ذخیره شود؟",()->{try{long id=db.add(finalName,finalValue,currentFolder,codeFormat);saveCodeImage(id,finalValue,codeFormat);refresh();toast("کد ساخته و ذخیره شد");}catch(Exception e){toast("ساخت کد ناموفق بود؛ محتوا یا طول آن را بررسی کن");}});}).show();}
    String journalDate(long millis){try{return new java.text.SimpleDateFormat("yyyy/MM/dd  HH:mm:ss",java.util.Locale.getDefault()).format(new java.util.Date(millis));}catch(Exception e){return String.valueOf(millis);}}
    void showJournal(long qrId){
        Cursor c=db.history(qrId);if(c.getCount()==0){c.close();new AlertDialog.Builder(this).setTitle("ژورنال").setMessage("هنوز تغییری ثبت نشده است.\nتغییرات بعدی به‌صورت خودکار اینجا ذخیره می‌شوند.").setPositiveButton("باشه",null).show();return;}
        ArrayList<Long> ids=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
        while(c.moveToNext()){long hid=c.getLong(0);ids.add(hid);String action=c.getString(2),name=c.getString(3);labels.add(journalDate(c.getLong(11))+"  ·  "+db.actionTitle(action)+"\n"+(name==null?"":name));}c.close();
        new AlertDialog.Builder(this).setTitle(qrId<0?"ژورنال تغییرات":"نسخه‌های این کد").setItems(labels.toArray(new String[0]),(d,w)->showJournalEntry(ids.get(w))).setPositiveButton("بستن",null).show();
    }
    void showJournalEntry(long historyId){
        Cursor c=db.historyEntry(historyId);if(!c.moveToFirst()){c.close();return;}
        long qrId=c.getLong(1);String action=c.getString(2),oldName=c.getString(3),oldDesc=c.getString(4),oldValue=c.getString(5),oldFormat=c.getString(6),newName=c.getString(7),newDesc=c.getString(8),newValue=c.getString(9),newFormat=c.getString(10);long time=c.getLong(11);c.close();
        String oldText=(oldValue==null||oldValue.isEmpty())?"—":oldValue,newText=(newValue==null||newValue.isEmpty())?"—":newValue;
        String message="زمان: "+journalDate(time)+"\nعملیات: "+db.actionTitle(action)+"\n\nOLD · نسخه قبلی\nنام: "+(oldName==null?"—":oldName)+"\nتوضیحات: "+(oldDesc==null?"—":oldDesc)+"\nنوع: "+(oldFormat==null?"—":formatTitle(oldFormat))+"\nمحتوا:\n"+oldText+"\n\nNEW · نسخه جدید\nنام: "+(newName==null?"—":newName)+"\nتوضیحات: "+(newDesc==null?"—":newDesc)+"\nنوع: "+(newFormat==null?"—":formatTitle(newFormat))+"\nمحتوا:\n"+newText;
        LinearLayout compare=new LinearLayout(this);compare.setOrientation(0);compare.setGravity(Gravity.CENTER);compare.setPadding(8,8,8,8);
        if(oldValue!=null&&!oldValue.isEmpty())compare.addView(journalCodeColumn("OLD · نسخه قبلی",oldValue,oldFormat),new LinearLayout.LayoutParams(0,-2,1));
        if(newValue!=null&&!newValue.isEmpty())compare.addView(journalCodeColumn("NEW · نسخه جدید",newValue,newFormat),new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout content=new LinearLayout(this);content.setOrientation(1);TextView details=label(message,11,ink);details.setPadding(12,12,12,12);content.addView(compare);content.addView(details);
        ScrollView scroll=new ScrollView(this);scroll.addView(content);
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("مقایسه نسخه‌های OLD و NEW").setView(scroll).setPositiveButton("بستن",null);
        if(oldValue!=null&&!oldValue.isEmpty()&&db.exists(qrId))b.setNeutralButton("بازگردانی OLD",(d,w)->confirmChange("تأیید بازگردانی نسخه قبلی","نسخه OLD جایگزین نسخه فعلی شود؟",()->{db.restoreOld(historyId);Cursor now=db.getRecord(qrId);if(now.moveToFirst())saveCodeImage(qrId,now.getString(2),now.getString(5));now.close();refresh();toast("نسخه OLD بازگردانی شد و در ژورنال ثبت شد");}));
        b.show();
    }
    View journalCodeColumn(String title,String value,String format){
        LinearLayout col=new LinearLayout(this);col.setOrientation(1);col.setGravity(Gravity.CENTER);col.setPadding(5,5,5,5);
        TextView heading=label(title,12,"OLD".equals(title.substring(0,3))?0xffffc16b:cyan);heading.setGravity(Gravity.CENTER);col.addView(heading);
        ImageView image=new ImageView(this);Bitmap bmp=createCodeBitmap(value,format);if(bmp!=null)image.setImageBitmap(bmp);image.setBackgroundColor(Color.WHITE);image.setPadding(5,5,5,5);image.setAdjustViewBounds(true);image.setScaleType(ImageView.ScaleType.FIT_CENTER);col.addView(image,new LinearLayout.LayoutParams(-1,180));
        return col;
    }
    Bitmap createCodeBitmap(String value,String format){
        Bitmap bitmap=null;try{BarcodeFormat bf=BarcodeFormat.valueOf(format==null?"QR_CODE":format);int width=320,height=(bf==BarcodeFormat.QR_CODE||bf==BarcodeFormat.DATA_MATRIX||bf==BarcodeFormat.AZTEC)?320:150;Map<EncodeHintType,Object> hints=new EnumMap<>(EncodeHintType.class);hints.put(EncodeHintType.CHARACTER_SET,"UTF-8");hints.put(EncodeHintType.MARGIN,2);if(bf==BarcodeFormat.QR_CODE)hints.put(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M);BitMatrix matrix=new MultiFormatWriter().encode(value,bf,width,height,hints);int[] px=new int[width*height];for(int y=0;y<height;y++)for(int x=0;x<width;x++)px[y*width+x]=matrix.get(x,y)?Color.BLACK:Color.WHITE;bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);bitmap.setPixels(px,0,width,0,0,width,height);return bitmap;}catch(Exception e){return null;}
    }

    void showHamburgerMenu(){
        if(menuPopup!=null&&menuPopup.isShowing()){menuPopup.dismiss();return;}
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(12,12,12,12);box.setBackground(rounded(panel,18));
        Button settings=small("⚙  تنظیمات");settings.setGravity(Gravity.CENTER);box.addView(settings,new LinearLayout.LayoutParams(220,48));settings.setOnClickListener(v->{if(menuPopup!=null)menuPopup.dismiss();showSettings();});
        menuPopup=new PopupWindow(box,-2,-2,true);menuPopup.setBackgroundDrawable(rounded(panel,18));menuPopup.setOutsideTouchable(true);menuPopup.setElevation(16);menuPopup.showAtLocation(findViewById(android.R.id.content),Gravity.TOP|Gravity.RIGHT,16,58);
    }
    void showSettings(){
        String[] options={tr("پروفایل"),tr("ظاهر برنامه"),tr("زبان برنامه"),tr("امنیت")};
        new AlertDialog.Builder(this).setTitle(tr("تنظیمات")).setItems(options,(d,w)->{if(w==0)showProfile();else if(w==1)showAppearanceSettings();else if(w==2)showLanguageSettings();else showSecuritySettings();}).setNegativeButton(tr("بستن"),null).show();
    }
    void showAppearanceSettings(){
        String[] modes={tr("روشن"),tr("تاریک")};int checked=getSharedPreferences("qrsaver",MODE_PRIVATE).getBoolean("theme_light",false)?1:0;
        new AlertDialog.Builder(this).setTitle(tr("ظاهر برنامه")).setSingleChoiceItems(modes,checked,(d,w)->{getSharedPreferences("qrsaver",MODE_PRIVATE).edit().putBoolean("theme_light",w==0).commit();d.dismiss();applyAppearance();getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);getWindow().getDecorView().setBackgroundColor(bg);recreate();}).setNegativeButton(tr("انصراف"),null).show();
    }
    void showLanguageSettings(){
        String[] values={"fa","en","ar"};String[] names={tr("فارسی"),tr("انگلیسی"),tr("عربی")};String current=getSharedPreferences("qrsaver",MODE_PRIVATE).getString("language","fa");int checked=0;for(int i=0;i<values.length;i++)if(values[i].equals(current))checked=i;
        new AlertDialog.Builder(this).setTitle(tr("زبان برنامه")).setSingleChoiceItems(names,checked,(d,w)->{getSharedPreferences("qrsaver",MODE_PRIVATE).edit().putString("language",values[w]).apply();d.dismiss();build();toast("زبان ذخیره شد");}).setNegativeButton(tr("انصراف"),null).show();
    }
    boolean isSecurityEnabled(){android.content.SharedPreferences p=getSharedPreferences("qrsaver",MODE_PRIVATE);return p.getBoolean("lock_password",false)||p.getBoolean("lock_pattern",false)||p.getBoolean("lock_biometric",false);}
    void showSecuritySettings(){
        android.content.SharedPreferences p=getSharedPreferences("qrsaver",MODE_PRIVATE);
        String[] items={p.getBoolean("lock_password",false)?"تغییر رمز عبور":"تنظیم رمز عبور",p.getBoolean("lock_pattern",false)?"تغییر الگو":"تنظیم الگوی ترسیمی",p.getBoolean("lock_biometric",false)?"غیرفعال‌کردن اثر انگشت":"فعال‌کردن اثر انگشت", "غیرفعال‌کردن قفل برنامه"};
        new AlertDialog.Builder(this).setTitle(tr("امنیت")).setItems(items,(d,w)->{if(w==0)setupPassword();else if(w==1)setupPattern();else if(w==2)toggleBiometric();else confirmChange("غیرفعال‌کردن امنیت","تمام روش‌های قفل برنامه غیرفعال شوند؟",()->{p.edit().remove("lock_password").remove("lock_pattern").remove("lock_biometric").remove("password_salt").remove("password_hash").remove("pattern_salt").remove("pattern_hash").apply();toast("قفل برنامه غیرفعال شد");});}).setNegativeButton(tr("بستن"),null).show();
    }
    void setupPassword(){
        EditText first=new EditText(this);first.setSingleLine(true);first.setInputType(129);first.setHint("رمز حداقل ۴ کاراکتر");
        new AlertDialog.Builder(this).setTitle("تنظیم رمز عبور").setView(first).setNegativeButton("انصراف",null).setPositiveButton("ادامه",(d,w)->{String value=first.getText().toString();if(value.length()<4){toast("رمز باید حداقل ۴ کاراکتر باشد");return;}EditText second=new EditText(this);second.setSingleLine(true);second.setInputType(129);second.setHint("تکرار رمز");new AlertDialog.Builder(this).setTitle("تأیید رمز").setView(second).setNegativeButton("انصراف",null).setPositiveButton("ذخیره",(dd,ww)->{if(!value.equals(second.getText().toString())){toast("رمزها یکسان نیستند");return;}saveCredential("password",value);getSharedPreferences("qrsaver",MODE_PRIVATE).edit().putBoolean("lock_password",true).apply();toast("رمز عبور فعال شد");}).show();}).show();
    }
    void setupPattern(){
        final String[] first={null};final PatternInput[] view={null};final AlertDialog[] dialog={null};
        TextView hint=label("یک الگوی حداقل ۴ نقطه‌ای رسم کن",16,ink);hint.setGravity(Gravity.CENTER);hint.setPadding(8,12,8,12);
        LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(1);wrap.setPadding(12,8,12,8);wrap.addView(hint);
        view[0]=new PatternInput(this);wrap.addView(view[0],new LinearLayout.LayoutParams(-1,380));
        dialog[0]=new AlertDialog.Builder(this).setTitle("تنظیم الگوی ترسیمی").setView(wrap).setNegativeButton("انصراف",null).create();
        view[0].listener=pattern->{if(pattern.length()<4){hint.setText("حداقل ۴ نقطه انتخاب کن؛ دوباره تلاش کن");view[0].reset();return;}if(first[0]==null){first[0]=pattern;hint.setText("حالا همان الگو را دوباره رسم کن");view[0].reset();}else if(first[0].equals(pattern)){saveCredential("pattern",pattern);getSharedPreferences("qrsaver",MODE_PRIVATE).edit().putBoolean("lock_pattern",true).apply();dialog[0].dismiss();toast("الگوی قفل فعال شد");}else{first[0]=null;hint.setText("الگوها یکسان نبودند؛ از ابتدا رسم کن");view[0].reset();}};
        dialog[0].show();
    }
    void toggleBiometric(){
        android.content.SharedPreferences p=getSharedPreferences("qrsaver",MODE_PRIVATE);
        if(p.getBoolean("lock_biometric",false)){p.edit().putBoolean("lock_biometric",false).apply();toast("ورود با اثر انگشت غیرفعال شد");return;}
        int can=BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK);
        if(can!=BiometricManager.BIOMETRIC_SUCCESS){toast("اثر انگشت روی گوشی ثبت یا قابل استفاده نیست");return;}
        if(!p.getBoolean("lock_password",false)&&!p.getBoolean("lock_pattern",false)){toast("ابتدا رمز عبور یا الگو را تنظیم کن");return;}
        p.edit().putBoolean("lock_biometric",true).apply();toast("ورود با اثر انگشت فعال شد");
    }
    void saveCredential(String type,String value){
        try{byte[] salt=new byte[16];new SecureRandom().nextBytes(salt);String hash=credentialHash(value,salt);android.content.SharedPreferences.Editor e=getSharedPreferences("qrsaver",MODE_PRIVATE).edit();e.putString(type+"_salt",android.util.Base64.encodeToString(salt,android.util.Base64.NO_WRAP));e.putString(type+"_hash",hash);e.apply();}catch(Exception ex){toast("ذخیره امن ناموفق بود");}
    }
    String credentialHash(String value,byte[] salt)throws Exception{PBEKeySpec spec=new PBEKeySpec(value.toCharArray(),salt,120000,256);byte[] out=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();spec.clearPassword();return android.util.Base64.encodeToString(out,android.util.Base64.NO_WRAP);}
    boolean verifyCredential(String type,String value){try{android.content.SharedPreferences p=getSharedPreferences("qrsaver",MODE_PRIVATE);String saltText=p.getString(type+"_salt",null),expected=p.getString(type+"_hash",null);if(saltText==null||expected==null)return false;byte[] salt=android.util.Base64.decode(saltText,android.util.Base64.NO_WRAP);return MessageDigest.isEqual(credentialHash(value,salt).getBytes(StandardCharsets.UTF_8),expected.getBytes(StandardCharsets.UTF_8));}catch(Exception e){return false;}}
    void showAppLock(){
        if(isFinishing()||appUnlocked)return;
        EditText input=new EditText(this);input.setSingleLine(true);input.setInputType(129);input.setHint("رمز عبور");
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(16,12,16,8);
        TextView title=label("QC BANK قفل است",19,ink);title.setGravity(Gravity.CENTER);box.addView(title);
        if(getSharedPreferences("qrsaver",MODE_PRIVATE).getBoolean("lock_password",false))box.addView(input);
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("باز کردن قفل QC BANK").setView(box).setCancelable(false);
        if(getSharedPreferences("qrsaver",MODE_PRIVATE).getBoolean("lock_password",false))b.setPositiveButton("باز کردن",(d,w)->{if(verifyCredential("password",input.getText().toString()))unlockApp();else{toast("رمز اشتباه است");new Handler().postDelayed(this::showAppLock,350);}});
        if(getSharedPreferences("qrsaver",MODE_PRIVATE).getBoolean("lock_pattern",false))b.setNeutralButton("استفاده از الگو",(d,w)->showPatternUnlock());
        b.setNegativeButton("اثر انگشت",(d,w)->authenticateBiometric());
        lockDialog=b.create();lockDialog.setCanceledOnTouchOutside(false);lockDialog.show();
        if(!getSharedPreferences("qrsaver",MODE_PRIVATE).getBoolean("lock_biometric",false)){lockDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setVisibility(View.GONE);}
        else if(!getSharedPreferences("qrsaver",MODE_PRIVATE).getBoolean("lock_password",false)&&!getSharedPreferences("qrsaver",MODE_PRIVATE).getBoolean("lock_pattern",false))new Handler().postDelayed(this::authenticateBiometric,250);
    }
    void unlockApp(){appUnlocked=true;if(lockDialog!=null&&lockDialog.isShowing())lockDialog.dismiss();toast("قفل باز شد");}
    void authenticateBiometric(){
        if(!getSharedPreferences("qrsaver",MODE_PRIVATE).getBoolean("lock_biometric",false))return;
        BiometricPrompt prompt=new BiometricPrompt(this,ContextCompat.getMainExecutor(this),new BiometricPrompt.AuthenticationCallback(){@Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result){super.onAuthenticationSucceeded(result);unlockApp();}@Override public void onAuthenticationError(int code,CharSequence msg){super.onAuthenticationError(code,msg);toast("احراز هویت انجام نشد");}});
        BiometricPrompt.PromptInfo info=new BiometricPrompt.PromptInfo.Builder().setTitle("باز کردن QC BANK").setSubtitle("اثر انگشت خود را تأیید کن").setNegativeButtonText("استفاده از رمز یا الگو").build();prompt.authenticate(info);
    }
    void showPatternUnlock(){
        PatternInput pv=new PatternInput(this);LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(1);wrap.setPadding(12,8,12,8);TextView hint=label("الگوی خود را رسم کن",16,ink);hint.setGravity(Gravity.CENTER);wrap.addView(hint);wrap.addView(pv,new LinearLayout.LayoutParams(-1,380));
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle("باز کردن با الگو").setView(wrap).setNegativeButton("انصراف",(d,w)->new Handler().postDelayed(this::showAppLock,250)).create();
        pv.listener=pattern->{if(verifyCredential("pattern",pattern)){dlg.dismiss();unlockApp();}else{hint.setText("الگو اشتباه است؛ دوباره تلاش کن");pv.reset();}};
        dlg.setCancelable(false);dlg.show();
    }
    interface PatternListener{void done(String pattern);}
    class PatternInput extends View{
        Paint paint=new Paint(3);ArrayList<Integer> points=new ArrayList<>();float[][] centers=new float[9][2];float lastX,lastY;PatternListener listener;
        PatternInput(Context c){super(c);setBackground(outlined(panel2,blue,22));setLayerType(View.LAYER_TYPE_SOFTWARE,null);setClickable(true);setFocusable(true);} int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
        void reset(){points.clear();invalidate();}
        protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight(),margin=dp(34),cell=Math.min((w-2*margin)/2f,(h-2*margin)/2f),sx=(w-cell*2)/2f,sy=(h-cell*2)/2f;for(int i=0;i<9;i++){centers[i][0]=sx+(i%3)*cell;centers[i][1]=sy+(i/3)*cell;}paint.setStrokeWidth(dp(4));paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStyle(Paint.Style.STROKE);paint.setColor(cyan);for(int k=1;k<points.size();k++){int a=points.get(k-1),b=points.get(k);c.drawLine(centers[a][0],centers[a][1],centers[b][0],centers[b][1],paint);}paint.setStyle(Paint.Style.FILL);for(int i=0;i<9;i++){paint.setColor(points.contains(i)?cyan:muted);c.drawCircle(centers[i][0],centers[i][1],points.contains(i)?dp(19):dp(14),paint);if(!points.contains(i)){paint.setColor(panel);c.drawCircle(centers[i][0],centers[i][1],dp(5),paint);}}}
        public boolean onTouchEvent(android.view.MotionEvent e){float x=e.getX(),y=e.getY();if(e.getAction()==MotionEvent.ACTION_DOWN||e.getAction()==MotionEvent.ACTION_MOVE){int found=-1;float best=Float.MAX_VALUE;for(int i=0;i<9;i++){float dx=x-centers[i][0],dy=y-centers[i][1],dist=dx*dx+dy*dy;if(dist<best&&dist<(dp(34)*dp(34))){best=dist;found=i;}}if(found>=0&&!points.contains(found))points.add(found);lastX=x;lastY=y;invalidate();return true;}if(e.getAction()==MotionEvent.ACTION_UP){StringBuilder out=new StringBuilder();for(int p:points)out.append(p);if(listener!=null)listener.done(out.toString());return true;}return true;}
    }

    void showProfile(){LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setGravity(Gravity.CENTER);box.setPadding(24,22,24,20);box.setBackground(rounded(panel,24));TextView avatar=label("QC",38,blue);avatar.setGravity(Gravity.CENTER);avatar.setTypeface(null,1);avatar.setBackground(rounded(panel2,100));LinearLayout.LayoutParams av=new LinearLayout.LayoutParams(116,116);av.gravity=Gravity.CENTER;box.addView(avatar,av);TextView name=label("QC BANK",24,ink);name.setGravity(Gravity.CENTER);name.setTypeface(null,1);box.addView(name);TextView sub=label("پروفایل رسمی برنامه",13,muted);sub.setGravity(Gravity.CENTER);box.addView(sub);TextView stats=label("تعداد کدهای ذخیره‌شده: "+db.count()+"\nتعداد پوشه‌ها: "+db.folderCount()+"\nنسخه: "+BuildConfig.VERSION_NAME+"\n\nحریم خصوصی: همه اطلاعات و تصاویر QR فقط روی همین گوشی نگهداری می‌شوند.\nبرای دریافت نسخه جدید از دکمه به‌روزرسانی استفاده کن.",13,ink);stats.setGravity(Gravity.CENTER);stats.setPadding(0,18,0,0);box.addView(stats);new AlertDialog.Builder(this).setView(box).setPositiveButton("بستن",null).setNeutralButton("بررسی به‌روزرسانی",(d,w)->checkForUpdates()).show();}
    void checkForUpdates(){
        ProgressDialog progress=new ProgressDialog(this);progress.setMessage("در حال بررسی نسخه جدید…");progress.setCancelable(false);progress.show();
        new AsyncTask<Void,Void,org.json.JSONObject>(){
            String error="";
            protected org.json.JSONObject doInBackground(Void...v){
                java.net.HttpURLConnection con=null;
                try{
                    java.net.URL url=new java.net.URL("https://api.github.com/repos/mo30manam-bit/radar-khabar-2026/releases?per_page=100");
                    con=(java.net.HttpURLConnection)url.openConnection();con.setRequestMethod("GET");con.setConnectTimeout(15000);con.setReadTimeout(20000);con.setRequestProperty("Accept","application/vnd.github+json");con.setRequestProperty("User-Agent","QC-BANK-Android-Updater");
                    int code=con.getResponseCode();if(code!=200)throw new Exception("HTTP "+code);
                    ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=con.getInputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))>0)out.write(buf,0,n);}
                    return new org.json.JSONObject().put("releases",new org.json.JSONArray(new String(out.toByteArray(),StandardCharsets.UTF_8)));
                }catch(Exception e){error=e.getMessage()==null?"خطای ارتباط":e.getMessage();return null;}finally{if(con!=null)con.disconnect();}
            }
            protected void onPostExecute(org.json.JSONObject release){
                if(progress.isShowing())progress.dismiss();
                if(release==null){new AlertDialog.Builder(MainActivity.this).setTitle("بررسی به‌روزرسانی ناموفق بود").setMessage("اتصال به سرور نسخه‌ها برقرار نشد. اینترنت را بررسی کن و دوباره تلاش کن.\\n"+error).setPositiveButton("تلاش دوباره",(d,w)->checkForUpdates()).setNegativeButton("بستن",null).show();return;}
                try{
                    final String prefix="qc-bank-android-v";
                    org.json.JSONArray releases=release.getJSONArray("releases");org.json.JSONObject selected=null;String latest="";
                    for(int r=0;r<releases.length();r++){
                        org.json.JSONObject candidate=releases.getJSONObject(r);
                        if(candidate.optBoolean("draft",false)||candidate.optBoolean("prerelease",false))continue;
                        String candidateTag=candidate.optString("tag_name","");
                        if(!candidateTag.startsWith(prefix))continue;
                        String candidateVersion=candidateTag.substring(prefix.length());
                        if(selected==null||compareVersions(candidateVersion,latest)>0){selected=candidate;latest=candidateVersion;}
                    }
                    if(selected==null)throw new Exception("هنوز انتشار رسمی QC BANK Android پیدا نشد.");
                    String apkUrl="",checksumUrl="";org.json.JSONArray assets=selected.getJSONArray("assets");
                    for(int i=0;i<assets.length();i++){
                        org.json.JSONObject a=assets.getJSONObject(i);String name=a.optString("name");
                        if("QC-BANK.apk".equals(name))apkUrl=a.optString("browser_download_url");
                        if("QC-BANK.apk.sha256".equals(name))checksumUrl=a.optString("browser_download_url");
                    }
                    if(!apkUrl.startsWith("https://github.com/")||!checksumUrl.startsWith("https://github.com/"))throw new Exception("فایل نصب یا فایل SHA256 در انتشار پیدا نشد.");
                    if(compareVersions(latest,BuildConfig.VERSION_NAME)<=0){new AlertDialog.Builder(MainActivity.this).setTitle("برنامه به‌روز است").setMessage("نسخه نصب‌شده: "+BuildConfig.VERSION_NAME+"\\nآخرین نسخه: "+latest).setPositiveButton("باشه",null).show();return;}
                    final String download=apkUrl,version=latest,checksum=checksumUrl;
                    new AlertDialog.Builder(MainActivity.this).setTitle("نسخه جدید QC BANK").setMessage("نسخه فعلی: "+BuildConfig.VERSION_NAME+"\\nنسخه جدید: "+version+"\\n\\nفایل دانلودشده پیش از نصب از نظر SHA256 بررسی می‌شود. اطلاعات و آرشیو کدها حفظ می‌شوند.").setNegativeButton("بعداً",null).setPositiveButton("دانلود و نصب",(d,w)->downloadUpdate(download,version,checksum)).show();
                }catch(Exception e){new AlertDialog.Builder(MainActivity.this).setTitle("اطلاعات انتشار نامعتبر است").setMessage(e.getMessage()).setPositiveButton("باشه",null).show();}
            }
        }.execute();
    }
    int compareVersions(String a,String b){try{String[] x=a.split("\\."),y=b.split("\\.");for(int i=0;i<Math.max(x.length,y.length);i++){int p=i<x.length?Integer.parseInt(x[i].replaceAll("[^0-9].*$","")):0,q=i<y.length?Integer.parseInt(y[i].replaceAll("[^0-9].*$","")):0;if(p!=q)return p>q?1:-1;}return 0;}catch(Exception e){return a.compareTo(b);}}
    void downloadUpdate(String url,String version,String checksumUrl){
        if(android.os.Build.VERSION.SDK_INT>=26&&!getPackageManager().canRequestPackageInstalls()){
            new AlertDialog.Builder(this).setTitle("اجازه نصب به‌روزرسانی").setMessage("برای نصب نسخه جدید، اجازه نصب برنامه از این منبع را فعال کن. بعد از برگشت، دوباره روی «به‌روزرسانی» بزن.").setNegativeButton("انصراف",null).setPositiveButton("رفتن به تنظیمات",(d,w)->{try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}catch(Exception e){toast("تنظیمات نصب در دسترس نیست");}}).show();return;
        }
        try{
            DownloadManager dm=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);
            if(updateReceiver!=null){try{unregisterReceiver(updateReceiver);}catch(Exception ignored){}updateReceiver=null;}
            updateReceiver=new BroadcastReceiver(){@Override public void onReceive(Context context,Intent intent){if(DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())&&intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID,-1)==getSharedPreferences("qrsaver",MODE_PRIVATE).getLong("update_download_id",-1)){updateDownloadId=intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID,-1);installDownloadedUpdate();}}};
            IntentFilter filter=new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);if(Build.VERSION.SDK_INT>=33)registerReceiver(updateReceiver,filter,Context.RECEIVER_EXPORTED);else registerReceiver(updateReceiver,filter);
            DownloadManager.Request request=new DownloadManager.Request(Uri.parse(url));
            request.setTitle("به‌روزرسانی QC BANK "+version);request.setDescription("دریافت و بررسی فایل نصب");request.setMimeType("application/vnd.android.package-archive");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,"QC-BANK-v"+version+".apk");
            updateDownloadId=dm.enqueue(request);
            getSharedPreferences("qrsaver",MODE_PRIVATE).edit().putLong("update_download_id",updateDownloadId).putBoolean("update_install_prompted",false).putString("update_download_version",version).putString("update_checksum_url",checksumUrl).apply();
            toast("دانلود آغاز شد؛ پس از اتمام، صحت فایل بررسی می‌شود");
        }catch(Exception e){toast("شروع دانلود ناموفق بود: "+e.getMessage());}
    }
    void installDownloadedUpdate(){
        if(updateVerificationRunning)return;
        try{
            android.content.SharedPreferences updatePrefs=getSharedPreferences("qrsaver",MODE_PRIVATE);
            updateDownloadId=updatePrefs.getLong("update_download_id",updateDownloadId);
            if(updateDownloadId<0)throw new Exception("شناسه دانلود به‌روزرسانی پیدا نشد");
            if(updatePrefs.getBoolean("update_install_prompted",false))return;
            if(Build.VERSION.SDK_INT>=26&&!getPackageManager().canRequestPackageInstalls())throw new Exception("اجازه نصب از این منبع غیرفعال است؛ از تنظیمات برنامه آن را فعال کن.");
            DownloadManager dm=(DownloadManager)getSystemService(DOWNLOAD_SERVICE);
            DownloadManager.Query q=new DownloadManager.Query().setFilterById(updateDownloadId);Cursor c=dm.query(q);boolean ok=false;String statusMessage="";
            if(c!=null&&c.moveToFirst()){int status=c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));ok=status==DownloadManager.STATUS_SUCCESSFUL;if(!ok)statusMessage=c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON));}if(c!=null)c.close();
            if(!ok)throw new Exception("دانلود کامل نشد. کد وضعیت: "+statusMessage);
            final Uri uri=dm.getUriForDownloadedFile(updateDownloadId);if(uri==null)throw new Exception("فایل دانلودشده پیدا نشد؛ پوشه Downloads را بررسی کن");
            final String checksumUrl=updatePrefs.getString("update_checksum_url","");
            if(!checksumUrl.startsWith("https://github.com/"))throw new Exception("آدرس فایل بررسی SHA256 معتبر نیست.");
            updateVerificationRunning=true;
            new AsyncTask<Void,Void,String>(){
                protected String doInBackground(Void...v){
                    java.net.HttpURLConnection con=null;
                    try{
                        con=(java.net.HttpURLConnection)new java.net.URL(checksumUrl).openConnection();
                        con.setConnectTimeout(15000);con.setReadTimeout(20000);con.setRequestProperty("User-Agent","QC-BANK-Android-Updater");
                        if(con.getResponseCode()!=200)throw new Exception("دریافت SHA256 ناموفق بود.");
                        ByteArrayOutputStream textOut=new ByteArrayOutputStream();
                        try(InputStream in=con.getInputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))>0)textOut.write(b,0,n);}
                        String checksumText=new String(textOut.toByteArray(),StandardCharsets.UTF_8).trim();
                        String expected=checksumText.split("\\s+")[0].toLowerCase(Locale.US);
                        if(expected.length()!=64||!expected.matches("[0-9a-f]{64}"))throw new Exception("مقدار SHA256 انتشار معتبر نیست.");
                        MessageDigest digest=MessageDigest.getInstance("SHA-256");
                        try(InputStream in=getContentResolver().openInputStream(uri)){
                            if(in==null)throw new Exception("فایل APK برای بررسی باز نشد.");
                            byte[] b=new byte[16384];int n;while((n=in.read(b))>0)digest.update(b,0,n);
                        }
                        StringBuilder actual=new StringBuilder();for(byte x:digest.digest())actual.append(String.format(Locale.US,"%02x",x&255));
                        if(!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),actual.toString().getBytes(StandardCharsets.US_ASCII)))throw new Exception("هش فایل نصب مطابقت ندارد؛ فایل دانلودشده قابل اعتماد نیست.");
                        return "";
                    }catch(Exception e){return e.getMessage()==null?"بررسی فایل ناموفق بود.":e.getMessage();}
                    finally{if(con!=null)con.disconnect();}
                }
                protected void onPostExecute(String error){
                    updateVerificationRunning=false;
                    if(!error.isEmpty()){
                        try{dm.remove(updateDownloadId);}catch(Exception ignored){}
                        updatePrefs.edit().remove("update_download_id").remove("update_download_version").remove("update_checksum_url").putBoolean("update_install_prompted",false).apply();
                        new AlertDialog.Builder(MainActivity.this).setTitle("بررسی امنیتی به‌روزرسانی ناموفق بود").setMessage(error+"\\nفایل نصب حذف شد و اجرا نمی‌شود.").setPositiveButton("باشه",null).show();
                        return;
                    }
                    try{
                        if(!createAutomaticBackup(true)){
                            updatePrefs.edit().putBoolean("update_install_prompted",false).apply();
                            new AlertDialog.Builder(MainActivity.this).setTitle("به‌روزرسانی متوقف شد").setMessage("ساخت نسخه پشتیبان پیش از نصب ناموفق بود؛ برای محافظت از اطلاعات، نصب شروع نشد. فضای خالی حافظه را بررسی کن.").setPositiveButton("باشه",null).show();
                            return;
                        }
                        Intent install=new Intent(Intent.ACTION_INSTALL_PACKAGE);install.setDataAndType(uri,"application/vnd.android.package-archive");
                        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);install.putExtra(Intent.EXTRA_RETURN_RESULT,true);
                        updatePrefs.edit().putBoolean("update_install_prompted",true).apply();
                        startActivityForResult(install,99);
                        toast("صحت فایل تأیید شد؛ نصب‌کننده اندروید باز شد");
                    }catch(Exception e){updatePrefs.edit().putBoolean("update_install_prompted",false).apply();new AlertDialog.Builder(MainActivity.this).setTitle("نصب به‌روزرسانی باز نشد").setMessage(e.getMessage()).setPositiveButton("باشه",null).show();}
                }
            }.execute();
        }catch(Exception e){new AlertDialog.Builder(this).setTitle("نصب خودکار باز نشد").setMessage(e.getMessage()+"\\nفایل دانلودشده در پوشه Downloads باقی می‌ماند.").setPositiveButton("باشه",null).show();}
    }
    @Override protected void onDestroy(){if(updateReceiver!=null){try{unregisterReceiver(updateReceiver);}catch(Exception ignored){}}super.onDestroy();}
    void showCodeImage(long id,String value,String format){
        File f=qrImageFile(id);
        if(!f.exists())ensureCodeImage(id,value,format);
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(12,10,12,8);
        content.setBackgroundColor(Color.WHITE);
        ImageView image=new ImageView(this);
        image.setImageURI(Uri.fromFile(f));
        image.setAdjustViewBounds(true);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setBackgroundColor(Color.WHITE);
        image.setPadding(10,10,10,10);
        content.addView(image,new LinearLayout.LayoutParams(-1,-2));
        TextView codeText=new TextView(this);
        codeText.setText(value==null?"":value);
        codeText.setTextColor(Color.BLACK);
        codeText.setTextSize(15);
        codeText.setGravity(Gravity.CENTER);
        codeText.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        codeText.setTextIsSelectable(true);
        codeText.setPadding(12,14,12,14);
        codeText.setBackgroundColor(0xfff0f2f5);
        LinearLayout.LayoutParams codeParams=new LinearLayout.LayoutParams(-1,-2);
        codeParams.topMargin=10;
        content.addView(codeText,codeParams);
        new AlertDialog.Builder(this)
            .setTitle(formatTitle(format)+" · تصویر و محتوای کد")
            .setView(content)
            .setPositiveButton("کپی محتوا",(d,w)->{
                ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Code",value==null?"":value));
                toast("محتوای کد کپی شد");
            })
            .setNegativeButton("بستن",null)
            .show();
    }
    File qrImageFile(long id){File dir=new File(getFilesDir(),"qr-images");if(!dir.exists())dir.mkdirs();return new File(dir,"qr_"+id+".png");}
    void saveQrImage(long id,String value){saveCodeImage(id,value,"QR_CODE");}
    void saveCodeImage(long id,String value,String format){Bitmap bitmap=null;try{BarcodeFormat bf=BarcodeFormat.valueOf(format);int width=(bf==BarcodeFormat.QR_CODE||bf==BarcodeFormat.DATA_MATRIX||bf==BarcodeFormat.AZTEC)?600:1000,height=(bf==BarcodeFormat.QR_CODE||bf==BarcodeFormat.DATA_MATRIX||bf==BarcodeFormat.AZTEC)?600:320;Map<EncodeHintType,Object> hints=new EnumMap<>(EncodeHintType.class);hints.put(EncodeHintType.CHARACTER_SET,"UTF-8");hints.put(EncodeHintType.MARGIN,2);if(bf==BarcodeFormat.QR_CODE)hints.put(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M);BitMatrix matrix=new MultiFormatWriter().encode(value,bf,width,height,hints);int[] px=new int[width*height];for(int y=0;y<height;y++)for(int x=0;x<width;x++)px[y*width+x]=matrix.get(x,y)?Color.BLACK:Color.WHITE;bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);bitmap.setPixels(px,0,width,0,0,width,height);try(FileOutputStream out=new FileOutputStream(qrImageFile(id))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);out.flush();}}catch(Exception e){android.util.Log.e("QCMan","Code image generation failed",e);}finally{if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();}}
    void ensureQrImage(long id,String value){ensureCodeImage(id,value,"QR_CODE");}
    void ensureCodeImage(long id,String value,String format){File f=qrImageFile(id);if(!f.exists()||f.length()==0)saveCodeImage(id,value,format==null?"QR_CODE":format);}
    void ensureAllQrImages(){Cursor c=db.search("");while(c.moveToNext())ensureCodeImage(c.getLong(0),c.getString(2),c.getString(5));c.close();}
    void deleteQrImage(long id){File f=qrImageFile(id);if(f.exists())f.delete();}
    void chooseQrImageExport(long id,String name){pendingImageId=id;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/png");String safe=name.replaceAll("[^\\p{L}\\p{N}._-]","_");i.putExtra(Intent.EXTRA_TITLE,(safe.isEmpty()?"QC-QR":safe)+".png");startActivityForResult(i,14);}
    void exportQrImage(Uri destination){if(pendingImageId<0)return;File src=qrImageFile(pendingImageId);try(InputStream in=new FileInputStream(src);OutputStream out=getContentResolver().openOutputStream(destination)){byte[] buf=new byte[8192];int n;while((n=in.read(buf))>0)out.write(buf,0,n);toast("تصویر QR با فرمت PNG ذخیره شد");}catch(Exception e){toast("خروجی تصویر ذخیره نشد");}finally{pendingImageId=-1;}}
    void shareFile(File file,String mime,String title){
        try{
            if(file==null||!file.exists()||file.length()==0){toast("فایل برای اشتراک‌گذاری پیدا نشد");return;}
            Uri uri=androidx.core.content.FileProvider.getUriForFile(this,getPackageName()+".fileprovider",file);
            Intent send=new Intent(Intent.ACTION_SEND);
            send.setType(mime);
            send.putExtra(Intent.EXTRA_STREAM,uri);
            send.putExtra(Intent.EXTRA_SUBJECT,title);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send,"اشتراک‌گذاری با"));
        }catch(Exception e){toast("اشتراک‌گذاری فایل انجام نشد: "+e.getMessage());}
    }
    static class FolderExportRow{
        String name,value,folder,description,format;
        FolderExportRow(String n,String v,String f,String d,String t){name=n;value=v;folder=f;description=d;format=t;}
    }
    void showFolderExportSelection(String folder){
        ArrayList<FolderExportRow> rows=new ArrayList<>();
        Cursor c=db.getReadableDatabase().rawQuery("SELECT name,value,folder,description,format FROM qr WHERE folder=? OR folder LIKE ? ORDER BY folder,name",new String[]{folder,folder+"/%"});
        while(c.moveToNext())rows.add(new FolderExportRow(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4)));
        c.close();
        if(rows.isEmpty()){toast("این پوشه و زیرپوشه‌هایش QR ذخیره‌شده‌ای برای اشتراک‌گذاری ندارند");return;}
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(12,6,12,6);box.setBackgroundColor(panel);
        TextView info=label("کدهایی را که می‌خواهی ارسال کنی انتخاب کن. قالب‌های آماده در این فهرست نمایش داده نمی‌شوند.",12,muted);box.addView(info);
        LinearLayout tools=new LinearLayout(this);tools.setOrientation(0);
        Button all=small("انتخاب همه");Button none=small("لغو انتخاب");tools.addView(all,new LinearLayout.LayoutParams(0,48,1));tools.addView(none,new LinearLayout.LayoutParams(0,48,1));box.addView(tools);
        ArrayList<CheckBox> checks=new ArrayList<>();
        for(FolderExportRow row:rows){
            LinearLayout item=new LinearLayout(this);item.setGravity(Gravity.CENTER_VERTICAL);item.setOrientation(0);item.setPadding(8,5,8,5);item.setBackground(rounded(panel2,10));
            LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,-2);ip.topMargin=5;box.addView(item,ip);
            CheckBox cb=new CheckBox(this);cb.setText(row.folder+"  •  "+row.name+"  ("+row.format+")");cb.setTextColor(ink);cb.setTextSize(13);cb.setMinHeight(48);cb.setPadding(8,4,8,4);cb.setEnabled(true);cb.setClickable(true);cb.setFocusable(true);cb.setButtonTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{cyan,muted}));cb.setChecked(true);
            checks.add(cb);item.addView(cb,new LinearLayout.LayoutParams(-1,-2));
            item.setOnClickListener(v->cb.setChecked(!cb.isChecked()));
        }
        all.setOnClickListener(v->{for(CheckBox cb:checks)cb.setChecked(true);});
        none.setOnClickListener(v->{for(CheckBox cb:checks)cb.setChecked(false);});
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setBackgroundColor(panel);scroll.addView(box);
        new AlertDialog.Builder(this).setTitle("انتخاب موارد برای اشتراک · "+folder).setView(scroll).setNegativeButton("انصراف",null).setPositiveButton("ادامه",(d,w)->{
            ArrayList<FolderExportRow> chosen=new ArrayList<>();for(int i=0;i<rows.size();i++)if(checks.get(i).isChecked())chosen.add(rows.get(i));
            if(chosen.isEmpty()){toast("حداقل یک کد را انتخاب کن");return;}chooseFolderExportFormat(folder,chosen);
        }).show();
    }
    void chooseFolderExportFormat(String folder,ArrayList<FolderExportRow> rows){
        String[] formats={"PDF","Excel (.xlsx)","اشتراک‌گذاری مستقیم متن (TXT)"};
        new AlertDialog.Builder(this).setTitle("قالب خروجی").setItems(formats,(d,which)->{
            boolean pdf=which==0;boolean xlsx=which==1;String ext=pdf?".pdf":(xlsx?".xlsx":".txt");String mime=pdf?"application/pdf":(xlsx?"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet":"text/plain");
            try{
                File dir=new File(getCacheDir(),"share");if(!dir.exists()&&!dir.mkdirs())throw new Exception("ساخت پوشه موقت ناموفق بود");
                String safe=folder.replaceAll("[^\\p{L}\\p{N}._-]","_");if(safe.isEmpty())safe="Folder";
                File target=new File(dir,"QC-"+safe+(pdf?"-Export.pdf":(xlsx?"-Export.xlsx":"-Export.txt")));
                if(pdf)writeFolderPdf(target,folder,rows);else if(xlsx)writeFolderXlsx(target,folder,rows);else writeFolderText(target,folder,rows);
                String outputLabel=pdf?"PDF":(xlsx?"Excel":"متن ساده");
                new AlertDialog.Builder(this).setTitle("فایل آماده شد").setMessage("خروجی "+outputLabel+" ساخته شد. می‌خواهی آن را ذخیره کنی یا ارسال؟")
                    .setPositiveButton("ذخیره در گوشی",(x,y)->{pendingFolderExportFile=target.getAbsolutePath();Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT);save.addCategory(Intent.CATEGORY_OPENABLE);save.setType(mime);save.putExtra(Intent.EXTRA_TITLE,target.getName());startActivityForResult(save,19);})
                    .setNegativeButton("ارسال",(x,y)->shareFile(target,mime,"محتوای پوشه "+folder))
                    .setNeutralButton("بستن",null).show();
            }catch(Exception e){toast("ساخت فایل خروجی ناموفق بود: "+e.getMessage());}
        }).show();
    }
    void writeFolderText(File target,String folder,ArrayList<FolderExportRow> rows)throws Exception{StringBuilder out=new StringBuilder("QC BANK - پوشه: ").append(folder).append("\n\n");for(FolderExportRow row:rows){out.append("نام: ").append(row.name).append("\n");out.append("محتوا: ").append(row.value).append("\n");out.append("نوع: ").append(row.format).append("\n");if(row.description!=null&&!row.description.trim().isEmpty())out.append("توضیحات: ").append(row.description).append("\n");out.append("پوشه: ").append(row.folder).append("\n\n");}try(FileOutputStream stream=new FileOutputStream(target)){stream.write(out.toString().getBytes(StandardCharsets.UTF_8));}}
    void writeFolderPdf(File target,String folder,ArrayList<FolderExportRow> rows)throws Exception{
        PdfDocument pdf=new PdfDocument();int pageNo=1;PdfDocument.Page page=pdf.startPage(new PdfDocument.PageInfo.Builder(595,842,pageNo).create());Canvas canvas=page.getCanvas();int y=42;
        TextPaint titlePaint=new TextPaint(Paint.ANTI_ALIAS_FLAG);titlePaint.setColor(Color.BLACK);titlePaint.setTextSize(18);titlePaint.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
        TextPaint bodyPaint=new TextPaint(Paint.ANTI_ALIAS_FLAG);bodyPaint.setColor(Color.BLACK);bodyPaint.setTextSize(11);
        y=drawPdfLayout(canvas,"گزارش پوشه: "+folder,titlePaint,535,30,y);
        y=drawPdfLayout(canvas,"تعداد موارد انتخاب‌شده: "+rows.size(),bodyPaint,535,30,y+4);
        for(int i=0;i<rows.size();i++){
            FolderExportRow r=rows.get(i);
            String block=(i+1)+". "+r.name+"\nپوشه: "+r.folder+"\nنوع: "+r.format+"\nمحتوا: "+(r.value==null?"":r.value)+"\nتوضیحات: "+(r.description==null?"":r.description)+"\n";
            StaticLayout layout=makePdfLayout(block,bodyPaint,535);
            if(y+layout.getHeight()+18>810){pdf.finishPage(page);pageNo++;page=pdf.startPage(new PdfDocument.PageInfo.Builder(595,842,pageNo).create());canvas=page.getCanvas();y=35;}
            canvas.save();canvas.translate(30,y);layout.draw(canvas);canvas.restore();y+=layout.getHeight()+16;
        }
        pdf.finishPage(page);try(FileOutputStream out=new FileOutputStream(target)){pdf.writeTo(out);}finally{pdf.close();}
    }
    int drawPdfLayout(Canvas canvas,String text,TextPaint paint,int width,int x,int y){StaticLayout l=makePdfLayout(text,paint,width);canvas.save();canvas.translate(x,y);l.draw(canvas);canvas.restore();return y+l.getHeight()+8;}
    StaticLayout makePdfLayout(String text,TextPaint paint,int width){return StaticLayout.Builder.obtain(text,0,text.length(),paint,width).setAlignment(Layout.Alignment.ALIGN_OPPOSITE).setTextDirection(TextDirectionHeuristics.RTL).setIncludePad(false).build();}
    String xmlEscape(String s){if(s==null)return "";return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&apos;");}
    String excelColumn(int n){String out="";while(n>0){int r=(n-1)%26;out=(char)('A'+r)+out;n=(n-1)/26;}return out;}
    void writeFolderXlsx(File target,String folder,ArrayList<FolderExportRow> rows)throws Exception{
        String[] headers={"نام","محتوا","پوشه","توضیحات","نوع"};StringBuilder sheet=new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetViews><sheetView workbookViewId=\"0\" rightToLeft=\"1\"/></sheetViews><sheetFormatPr defaultRowHeight=\"18\"/><sheetData>");
        for(int r=0;r<=rows.size();r++){sheet.append("<row r=\"").append(r+1).append("\">");for(int col=0;col<5;col++){String value;if(r==0)value=headers[col];else{FolderExportRow item=rows.get(r-1);switch(col){case 0:value=item.name;break;case 1:value=item.value;break;case 2:value=item.folder;break;case 3:value=item.description;break;default:value=item.format;}}String ref=excelColumn(col+1)+(r+1);sheet.append("<c r=\"").append(ref).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">").append(xmlEscape(value)).append("</t></is></c>");}sheet.append("</row>");}
        sheet.append("</sheetData></worksheet>");
        try(ZipOutputStream zip=new ZipOutputStream(new FileOutputStream(target),StandardCharsets.UTF_8)){
            putZipText(zip,"[Content_Types].xml","<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>");
            putZipText(zip,"_rels/.rels","<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
            putZipText(zip,"xl/workbook.xml","<?xml version=\"1.0\" encoding=\"UTF-8\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\""+xmlEscape(folder.length()>31?folder.substring(folder.length()-31):folder)+"\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
            putZipText(zip,"xl/_rels/workbook.xml.rels","<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>");
            putZipText(zip,"xl/worksheets/sheet1.xml",sheet.toString());
        }
    }
    void putZipText(ZipOutputStream zip,String name,String value)throws Exception{zip.putNextEntry(new ZipEntry(name));zip.write(value.getBytes(StandardCharsets.UTF_8));zip.closeEntry();}
    void writeFolderExport(Uri destination){
        String path=pendingFolderExportFile;pendingFolderExportFile="";
        try(InputStream in=new FileInputStream(path);OutputStream out=getContentResolver().openOutputStream(destination)){if(out==null)throw new Exception("دسترسی ذخیره‌سازی فراهم نشد");byte[] b=new byte[8192];int n;while((n=in.read(b))>0)out.write(b,0,n);toast("فایل خروجی در گوشی ذخیره شد");}
        catch(Exception e){toast("ذخیره فایل خروجی ناموفق بود: "+e.getMessage());}
        finally{if(path!=null&&!path.isEmpty())new File(path).delete();}
    }
    void shareQrImage(long id,String name){
        File source=qrImageFile(id);
        if(!source.exists()){toast("تصویر کد موجود نیست");return;}
        shareFile(source,"image/png",name+".png");
    }
    void shareAppApk(){
        try{
            File source=new File(getApplicationInfo().sourceDir);
            File dir=new File(getCacheDir(),"share");
            if(!dir.exists()&&!dir.mkdirs())throw new Exception("ساخت پوشه موقت ناموفق بود");
            File target=new File(dir,"QC-Man-v"+BuildConfig.VERSION_NAME+".apk");
            try(InputStream in=new FileInputStream(source);OutputStream out=new FileOutputStream(target)){
                byte[] buffer=new byte[8192];int count;while((count=in.read(buffer))>0)out.write(buffer,0,count);
            }
            shareFile(target,"application/vnd.android.package-archive", "QC BANK نسخه "+BuildConfig.VERSION_NAME);
        }catch(Exception e){toast("آماده‌سازی فایل نصب ناموفق بود: "+e.getMessage());}
    }
    void shareArchiveFile(){
        try{
            File dir=new File(getCacheDir(),"share");
            if(!dir.exists()&&!dir.mkdirs())throw new Exception("ساخت پوشه موقت ناموفق بود");
            File target=new File(dir,"QC-Man-Archive.json");
            try(FileOutputStream out=new FileOutputStream(target)){out.write(db.exportJson().getBytes(StandardCharsets.UTF_8));out.flush();}
            shareFile(target,"application/json","آرشیو QC BANK");
        }catch(Exception e){toast("ساخت فایل آرشیو ناموفق بود: "+e.getMessage());}
    }
    void showTemplates(){String[] a={"ذخیره آرشیو فعلی به‌عنوان قالب پیش‌فرض","ساخت مجدد از قالب پیش‌فرض","خروجی قالب برای گوشی دیگر","وارد کردن قالب از فایل"};new AlertDialog.Builder(this).setTitle("قالب پوشه و QR").setItems(a,(d,w)->{if(w==0){confirmChange("تأیید ذخیره قالب","وضعیت فعلی پوشه‌ها و آرشیو به‌عنوان قالب پیش‌فرض ذخیره شود؟",()->{getSharedPreferences("qrsaver",MODE_PRIVATE).edit().putString("default_template",db.exportJson()).apply();toast("قالب پیش‌فرض ذخیره شد");});}else if(w==1){String t=getSharedPreferences("qrsaver",MODE_PRIVATE).getString("default_template","");if(t.isEmpty()){toast("هنوز قالبی ذخیره نشده");return;}confirmChange("تأیید ساخت مجدد قالب","اطلاعات قالب پیش‌فرض به آرشیو فعلی اضافه شود؟",()->{try{db.importJson(t);ensureAllQrImages();refresh();toast("ساختار قالب دوباره ساخته شد");}catch(Exception e){toast("قالب ذخیره‌شده معتبر نیست");}});}else if(w==2){pendingTemplate=db.exportJson();Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");i.putExtra(Intent.EXTRA_TITLE,"qr-folder-template.json");startActivityForResult(i,12);}else{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");startActivityForResult(i,13);}}).show();}
    void writeTemplate(Uri u){try(OutputStream o=getContentResolver().openOutputStream(u)){o.write(pendingTemplate.getBytes("UTF-8"));toast("فایل قالب آماده شد");}catch(Exception e){toast("ذخیره قالب ناموفق بود");}}
    void readTemplate(Uri u){try(InputStream in=getContentResolver().openInputStream(u)){ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] z=new byte[8192];int n;while((n=in.read(z))>0)b.write(z,0,n);String imported=new String(b.toByteArray(),"UTF-8");confirmChange("تأیید وارد کردن قالب","اطلاعات این فایل به آرشیو فعلی اضافه شود؟",()->{try{db.importJson(imported);ensureAllQrImages();refresh();toast("قالب وارد شد");}catch(Exception e){toast("فایل قالب معتبر نیست");}});}catch(Exception e){toast("فایل قالب معتبر نیست");}}
    Button small(String s){Button b=new Button(this);b.setText(tr(s));b.setTextSize(11);b.setTextColor(cyan);b.setAllCaps(false);b.setTypeface(uiFont!=null?uiFont:Typeface.create("sans-serif",Typeface.NORMAL));b.setPadding(10,6,10,6);b.setMinHeight(0);b.setStateListAnimator(null);b.setBackground(rounded(panel2,14));return b;}
    int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    class HeaderGlyph extends View{
        final boolean menu; final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        HeaderGlyph(Context c,boolean isMenu){super(c);menu=isMenu;setBackground(rounded(panel2,dp(14)));setClickable(true);setFocusable(true);setContentDescription(menu?"منوی اصلی":"تقویم");}
        @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float cx=getWidth()/2f,cy=getHeight()/2f;paint.setColor(menu?ink:cyan);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2.2f));paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);if(menu){for(int n=-1;n<=1;n++){float y=cy+n*dp(7);canvas.drawLine(cx-dp(8),y,cx+dp(8),y,paint);}}else{RectF r=new RectF(cx-dp(10),cy-dp(10),cx+dp(10),cy+dp(10));canvas.drawRoundRect(r,dp(2.5f),dp(2.5f),paint);canvas.drawLine(r.left,cy-dp(3),r.right,cy-dp(3),paint);paint.setStrokeWidth(dp(2.5f));canvas.drawLine(cx-dp(5),cy-dp(13),cx-dp(5),cy-dp(7),paint);canvas.drawLine(cx+dp(5),cy-dp(13),cx+dp(5),cy-dp(7),paint);paint.setStyle(Paint.Style.FILL);canvas.drawCircle(cx-dp(4),cy+dp(2),dp(1.2f),paint);canvas.drawCircle(cx+dp(2),cy+dp(2),dp(1.2f),paint);canvas.drawCircle(cx-dp(4),cy+dp(7),dp(1.2f),paint);canvas.drawCircle(cx+dp(2),cy+dp(7),dp(1.2f),paint);}}
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    static class DB extends SQLiteOpenHelper{
        DB(Context c){super(c,"qrsaver.db",null,9);}
        public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE qr(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,value TEXT NOT NULL,folder TEXT NOT NULL DEFAULT '',description TEXT NOT NULL DEFAULT '')");d.execSQL("CREATE TABLE folders(path TEXT PRIMARY KEY)");d.execSQL("ALTER TABLE qr ADD COLUMN marked INTEGER NOT NULL DEFAULT 0");d.execSQL("ALTER TABLE qr ADD COLUMN format TEXT NOT NULL DEFAULT 'QR_CODE'");d.execSQL("CREATE TABLE qr_history(id INTEGER PRIMARY KEY AUTOINCREMENT,qr_id INTEGER NOT NULL,action TEXT NOT NULL,old_name TEXT,old_description TEXT,old_value TEXT,old_format TEXT,new_name TEXT,new_description TEXT,new_value TEXT,new_format TEXT,created_at INTEGER NOT NULL)");d.execSQL("CREATE TABLE bank_templates(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL UNIQUE)");d.execSQL("CREATE TABLE bank_templates_v2(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,folder TEXT NOT NULL,UNIQUE(name,folder))");d.execSQL("CREATE TABLE bank_template_meta(key TEXT PRIMARY KEY,value TEXT NOT NULL)");d.execSQL("CREATE TABLE calendar_events(id INTEGER PRIMARY KEY AUTOINCREMENT,event_date TEXT NOT NULL,title TEXT NOT NULL,created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");}
        public void onUpgrade(SQLiteDatabase d,int oldV,int newV){if(oldV<2){d.execSQL("CREATE TABLE IF NOT EXISTS folders(path TEXT PRIMARY KEY)");Cursor c=d.rawQuery("SELECT DISTINCT folder FROM qr WHERE folder<>''",null);while(c.moveToNext()){String path=c.getString(0),cur="";for(String part:path.split("/")){if(part.isEmpty())continue;cur=cur.isEmpty()?part:cur+"/"+part;ContentValues x=new ContentValues();x.put("path",cur);d.insertWithOnConflict("folders",null,x,SQLiteDatabase.CONFLICT_IGNORE);}}c.close();}if(oldV<3)d.execSQL("ALTER TABLE qr ADD COLUMN marked INTEGER NOT NULL DEFAULT 0");if(oldV<4)d.execSQL("ALTER TABLE qr ADD COLUMN format TEXT NOT NULL DEFAULT 'QR_CODE'");if(oldV<5)d.execSQL("ALTER TABLE qr ADD COLUMN description TEXT NOT NULL DEFAULT ''");if(oldV<6)d.execSQL("CREATE TABLE IF NOT EXISTS qr_history(id INTEGER PRIMARY KEY AUTOINCREMENT,qr_id INTEGER NOT NULL,action TEXT NOT NULL,old_name TEXT,old_description TEXT,old_value TEXT,old_format TEXT,new_name TEXT,new_description TEXT,new_value TEXT,new_format TEXT,created_at INTEGER NOT NULL)");if(oldV<7)d.execSQL("CREATE TABLE IF NOT EXISTS bank_templates(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL UNIQUE)");if(oldV<8){d.execSQL("CREATE TABLE IF NOT EXISTS bank_templates_v2(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,folder TEXT NOT NULL,UNIQUE(name,folder))");d.execSQL("CREATE TABLE IF NOT EXISTS bank_template_meta(key TEXT PRIMARY KEY,value TEXT NOT NULL)");d.execSQL("INSERT OR IGNORE INTO bank_templates_v2(name,folder) SELECT name,'بانک' FROM bank_templates");}if(oldV<9)d.execSQL("CREATE TABLE IF NOT EXISTS calendar_events(id INTEGER PRIMARY KEY AUTOINCREMENT,event_date TEXT NOT NULL,title TEXT NOT NULL,created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");}
        String[] bankDefaults(){return new String[]{"ادورستاتینگ لایت","اروکی چپ","اروکی راست","اسپشیال الکترونیک","استکر","اس اُ پی","اس آی یو","ای پی پی","آر اف یونیت","آر بی","آی بی سی","آی دایرکت","بارکد خوان","برد زک","برد وی دی","پاور دیستری بیوتر","پرزنتر استکر","پرینتر","پین پد ۱","پین پد ۲","پی سی","تاچ اسکرین","دستگاه اصلی","دوربین","دیستری بورد","دی آی یو","سنترال پاور","شاتر آی دی کی جی","شاتر دیسپنسر","شوک سنسور","فینگر پرینت","کاتر پرینتر","کارتخوان","کاستومتر پنل لایت","کاست ۱","کاست ۲","کاست ۳","کاست ۴","کاست ۵","کلمپ","مانیتور","وای آداپتور","وی ان بی","وی ماژول ۱ و ۲","وی ماژول ۳ و ۴","بارکد دستگاه اصلی مدل 2150 XE","پاور پی سی","hard","mainboard","ram","cd rom","کاست ریجکت","کارت فیت وین","فریم فیس"};}
        void seedBankFolder(String folder){SQLiteDatabase d=getWritableDatabase();for(String n:bankDefaults()){ContentValues x=new ContentValues();x.put("name",n);x.put("folder",folder);d.insertWithOnConflict("bank_templates_v2",null,x,SQLiteDatabase.CONFLICT_IGNORE);}}
        void ensureBankDefaults(){SQLiteDatabase d=getWritableDatabase();d.execSQL("CREATE TABLE IF NOT EXISTS bank_templates_v2(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,folder TEXT NOT NULL,UNIQUE(name,folder))");d.execSQL("CREATE TABLE IF NOT EXISTS bank_template_meta(key TEXT PRIMARY KEY,value TEXT NOT NULL)");}
        String[] qcBankHardwareTitles(){return new String[]{"RAM1","RAM2","Mainboard","Hard","CD ROM","PC","PC Power","Fitwin","Card Capture","Network","Sound Card","Frame Face","پاور دیستری بیوتر","بارکد دستگاه اصلی","آر اف یونیت (RF Unit)","آر بی (RB)","آی بی سی (IBC)","آی دایرکت (iDirect)","ادورستاتینگ لایت","اروکی چپ","اروکی راست","اس آی یو (SIU)","اس اُ پی (SOP)","استکر (Stacker)","اسپشیال الکترونیک","ای پی پی (EPP)","برد زک","برد وی دی","تاچ اسکرین","دستگاه اصلی","دوربین","دی آی یو (DIU)","دیستری بورد","سنترال پاور","شاتر آی دی کی جی","شاتر دیسپنسر","شوک سنسور","مانیتور","هوسینگ","وای آداپتور","وی ان بی (VNB)","وی ماژول ۱ و ۲","وی ماژول ۳ و ۴","پرزنتر استکر","پرینتر","پین پد ۱","پین پد ۲","کاتر پرینتر","کارتخوان","کاست ریجکت","کاست ۱","کاست ۲","کاست ۳","کاست ۴","کاست ۵","کاستومتر پنل لایت","کلمپ","فینگر پرینت"};}
        void ensureQcBankHardwareCatalog(String folder){
            SQLiteDatabase d=getWritableDatabase();
            String key="qc_bank_hardware_catalog_v1:"+folder;
            Cursor check=d.rawQuery("SELECT 1 FROM bank_template_meta WHERE key=?",new String[]{key});
            boolean seeded=check.moveToFirst();check.close();
            if(seeded)return;
            d.beginTransaction();
            try{
                for(String title:qcBankHardwareTitles()){
                    ContentValues item=new ContentValues();item.put("name",title);item.put("folder",folder);
                    d.insertWithOnConflict("bank_templates_v2",null,item,SQLiteDatabase.CONFLICT_IGNORE);
                }
                ContentValues flag=new ContentValues();flag.put("key",key);flag.put("value","1");
                d.insertWithOnConflict("bank_template_meta",null,flag,SQLiteDatabase.CONFLICT_IGNORE);
                d.setTransactionSuccessful();
            }finally{d.endTransaction();}
        }

        void clearLegacyRootBank(){SQLiteDatabase d=getWritableDatabase();d.delete("bank_templates","1",null);d.delete("bank_template_meta","key='root_seeded' OR key='folder_seeded:بانک' OR key LIKE 'folder_seeded:بانک/%'",null);}
        void createBankFolder(String folder){addFolderPath(folder);seedBankFolder(folder);}
        void ensureBankFolderDefaults(String folder){SQLiteDatabase d=getWritableDatabase();String key="folder_seeded:"+folder;Cursor c=d.rawQuery("SELECT 1 FROM bank_template_meta WHERE key=?",new String[]{key});boolean seeded=c.moveToFirst();c.close();if(!seeded){seedBankFolder(folder);ContentValues flag=new ContentValues();flag.put("key",key);flag.put("value","1");d.insertWithOnConflict("bank_template_meta",null,flag,SQLiteDatabase.CONFLICT_IGNORE);}String partsKey="atm_parts_v1:"+folder;c=d.rawQuery("SELECT 1 FROM bank_template_meta WHERE key=?",new String[]{partsKey});boolean partsSeeded=c.moveToFirst();c.close();if(!partsSeeded){String[] parts={"پین پد ۱","پین پد ۲","وی ان بی","دی آی یو","آی دایرکت","آر اف یونیت"};for(String n:parts){ContentValues item=new ContentValues();item.put("name",n);item.put("folder",folder);d.insertWithOnConflict("bank_templates_v2",null,item,SQLiteDatabase.CONFLICT_IGNORE);}ContentValues flag=new ContentValues();flag.put("key",partsKey);flag.put("value","1");d.insertWithOnConflict("bank_template_meta",null,flag,SQLiteDatabase.CONFLICT_IGNORE);}String extraKey="atm_parts_v2:"+folder;c=d.rawQuery("SELECT 1 FROM bank_template_meta WHERE key=?",new String[]{extraKey});boolean extraSeeded=c.moveToFirst();c.close();if(!extraSeeded){String[] extra={"اس آی یو","فینگر پرینت","برد وی دی","اروکی راست","اروکی چپ","تاچ اسکرین"};for(String n:extra){ContentValues item=new ContentValues();item.put("name",n);item.put("folder",folder);d.insertWithOnConflict("bank_templates_v2",null,item,SQLiteDatabase.CONFLICT_IGNORE);}ContentValues flag=new ContentValues();flag.put("key",extraKey);flag.put("value","1");d.insertWithOnConflict("bank_template_meta",null,flag,SQLiteDatabase.CONFLICT_IGNORE);}String terminalKey="bank_export_terminal_banderkong_1437_v1";if("بانک صادرات پایانه بار بندرکنگ1437".equals(folder)){c=d.rawQuery("SELECT 1 FROM bank_template_meta WHERE key=?",new String[]{terminalKey});boolean terminalSeeded=c.moveToFirst();c.close();if(!terminalSeeded){String[] terminalTitles={"بارکد دستگاه اصلی مدل 2150 XE","پاور پی سی","hard","mainboard","ram","cd rom","کاست ریجکت","کارت فیت وین","فریم فیس"};for(String n:terminalTitles){ContentValues item=new ContentValues();item.put("name",n);item.put("folder",folder);d.insertWithOnConflict("bank_templates_v2",null,item,SQLiteDatabase.CONFLICT_IGNORE);}ContentValues flag=new ContentValues();flag.put("key",terminalKey);flag.put("value","1");d.insertWithOnConflict("bank_template_meta",null,flag,SQLiteDatabase.CONFLICT_IGNORE);}}}
        int duplicateBankTemplateFolder(String source,String destination){
            SQLiteDatabase d=getWritableDatabase();
            Cursor exists=d.rawQuery("SELECT COUNT(*) FROM folders WHERE path=?",new String[]{destination});
            exists.moveToFirst();boolean already=exists.getInt(0)>0;exists.close();if(already)return -1;
            Cursor sourceItems=d.rawQuery("SELECT name FROM bank_templates_v2 WHERE folder=? ORDER BY id",new String[]{source});
            Cursor sourceRecords=d.rawQuery("SELECT COUNT(*) FROM qr WHERE folder=?",new String[]{source});
            sourceRecords.moveToFirst();int recordCount=sourceRecords.getInt(0);sourceRecords.close();
            boolean hasTemplates=sourceItems.moveToFirst();
            if(!hasTemplates&&recordCount==0){sourceItems.close();return 0;}
            int copied=0;d.beginTransaction();
            try{
                addFolderPath(destination);
                if(hasTemplates)do{ContentValues item=new ContentValues();item.put("name",sourceItems.getString(0));item.put("folder",destination);if(d.insertWithOnConflict("bank_templates_v2",null,item,SQLiteDatabase.CONFLICT_IGNORE)!=-1)copied++;}while(sourceItems.moveToNext());
                sourceItems.close();
                d.execSQL("INSERT INTO qr(name,value,folder,description,marked,format) SELECT name,value,?,description,marked,format FROM qr WHERE folder=?",new Object[]{destination,source});
                copied+=recordCount;
                d.setTransactionSuccessful();
            }finally{d.endTransaction();if(!sourceItems.isClosed())sourceItems.close();}
            return copied;
        }
        Cursor folderRecords(String path){return getReadableDatabase().rawQuery("SELECT id,folder FROM qr WHERE folder=? OR folder LIKE ? ORDER BY id",new String[]{path,path+"/%"});}
        void deleteFolderTree(String path){SQLiteDatabase d=getWritableDatabase();d.delete("bank_templates_v2","folder=? OR folder LIKE ?",new String[]{path,path+"/%"});d.delete("folders","path=? OR path LIKE ?",new String[]{path,path+"/%"});}
        Cursor bankTemplates(String folder){return getReadableDatabase().rawQuery("SELECT id,name FROM bank_templates_v2 WHERE folder=? ORDER BY id",new String[]{folder});}
        int bankTemplateCount(String folder){Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM bank_templates_v2 WHERE folder=?",new String[]{folder});c.moveToFirst();int n=c.getInt(0);c.close();return n;}
        boolean addBankTemplate(String folder,String name){ContentValues x=new ContentValues();x.put("name",name);x.put("folder",folder);return getWritableDatabase().insertWithOnConflict("bank_templates_v2",null,x,SQLiteDatabase.CONFLICT_IGNORE)!=-1;}
        boolean renameBankTemplate(long id,String name){ContentValues x=new ContentValues();x.put("name",name);return getWritableDatabase().updateWithOnConflict("bank_templates_v2",x,"id=?",new String[]{String.valueOf(id)},SQLiteDatabase.CONFLICT_IGNORE)>0;}
        void deleteBankTemplate(long id){getWritableDatabase().delete("bank_templates_v2","id=?",new String[]{String.valueOf(id)});}
        long add(String n,String v,String f){return add(n,v,"",f,"QR_CODE");}
        long add(String n,String v,String f,String format){return add(n,v,"",f,format);}
        long add(String n,String v,String description,String f,String format){ContentValues x=new ContentValues();x.put("name",n);x.put("value",v);x.put("description",description);x.put("folder",f);x.put("format",format);long id=getWritableDatabase().insert("qr",null,x);addFolderPath(f);logHistory(id,"CREATE",null,null,null,null,n,description,v,format);return id;}
        Cursor findDuplicateCodes(String value,String format,long excludeId){return getReadableDatabase().rawQuery("SELECT id,name,folder FROM qr WHERE value=? AND format=? AND id<>? ORDER BY folder,name,id",new String[]{value,format,String.valueOf(excludeId)});}
        void moveAndUpdateRecord(long id,String n,String description,String value,String format,String folder){
            String destination=folder==null?"":folder.trim().replaceAll("^/+|/+$","");
            Cursor c=getRecord(id);String on="",od="",ov="",of="QR_CODE";
            if(c.moveToFirst()){on=c.getString(1);ov=c.getString(2);of=c.getString(5);od=c.getString(6);}c.close();
            SQLiteDatabase d=getWritableDatabase();d.beginTransaction();
            try{
                addFolderPath(destination);
                ContentValues x=new ContentValues();x.put("name",n);x.put("description",description);x.put("value",value);x.put("format",format);x.put("folder",destination);
                d.update("qr",x,"id=?",new String[]{String.valueOf(id)});
                logHistory(id,"MOVE",on,od,ov,of,n,description,value,format);
                d.setTransactionSuccessful();
            }finally{d.endTransaction();}
        }
        void updateRecord(long id,String n,String description,String value,String format){updateRecord(id,n,description,value,format,"EDIT");}
        void updateRecord(long id,String n,String description,String value,String format,String action){Cursor c=getRecord(id);String on="",od="",ov="",of="QR_CODE";if(c.moveToFirst()){on=c.getString(1);ov=c.getString(2);of=c.getString(5);od=c.getString(6);}c.close();ContentValues x=new ContentValues();x.put("name",n);x.put("description",description);x.put("value",value);x.put("format",format);getWritableDatabase().update("qr",x,"id=?",new String[]{String.valueOf(id)});logHistory(id,action,on,od,ov,of,n,description,value,format);}
        void setMarked(long id,boolean marked){ContentValues x=new ContentValues();x.put("marked",marked?1:0);getWritableDatabase().update("qr",x,"id=?",new String[]{String.valueOf(id)});}
        void addFolder(String p){addFolderPath(p);}
        int deleteEmptyFolder(String path){SQLiteDatabase d=getWritableDatabase();Cursor q=d.rawQuery("SELECT COUNT(*) FROM qr WHERE folder=?",new String[]{path});q.moveToFirst();int records=q.getInt(0);q.close();if(records>0)return 0;Cursor f=d.rawQuery("SELECT COUNT(*) FROM folders WHERE path LIKE ?",new String[]{path+"/%"});f.moveToFirst();int children=f.getInt(0);f.close();if(children>0)return -1;return d.delete("folders","path=?",new String[]{path})>0?1:0;}
        void addFolderPath(String p){if(p==null||p.trim().isEmpty())return;String cur="";for(String part:p.split("/")){if(part.isEmpty())continue;cur=cur.isEmpty()?part:cur+"/"+part;ContentValues x=new ContentValues();x.put("path",cur);getWritableDatabase().insertWithOnConflict("folders",null,x,SQLiteDatabase.CONFLICT_IGNORE);}}
        Cursor folders(){return getReadableDatabase().rawQuery("SELECT path FROM folders ORDER BY path",null);}
        int folderCount(){Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM folders",null);c.moveToFirst();int n=c.getInt(0);c.close();return n;}
        void renameQr(long id,String n){Cursor c=getRecord(id);String old="",desc="",value="",format="QR_CODE";if(c.moveToFirst()){old=c.getString(1);value=c.getString(2);format=c.getString(5);desc=c.getString(6);}c.close();ContentValues x=new ContentValues();x.put("name",n);getWritableDatabase().update("qr",x,"id=?",new String[]{String.valueOf(id)});logHistory(id,"RENAME",old,desc,value,format,n,desc,value,format);}
        void deleteMany(Set<Long> ids){for(Long id:ids)delete(id);}
        void renameFolder(String old,String name){String next=old.contains("/")?old.substring(0,old.lastIndexOf('/')+1)+name:name;SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{ContentValues x=new ContentValues();x.put("folder",next);d.update("qr",x,"folder=?",new String[]{old});d.update("qr",x,"folder LIKE ?",new String[]{old+"/%"});Cursor c=d.rawQuery("SELECT path FROM folders WHERE path=? OR path LIKE ?",new String[]{old,old+"/%"});ArrayList<String> ps=new ArrayList<>();while(c.moveToNext())ps.add(c.getString(0));c.close();d.delete("folders","path=? OR path LIKE ?",new String[]{old,old+"/%"});for(String p:ps){ContentValues z=new ContentValues();z.put("path",next+p.substring(old.length()));d.insertWithOnConflict("folders",null,z,SQLiteDatabase.CONFLICT_REPLACE);}d.setTransactionSuccessful();}finally{d.endTransaction();}}
        String exportJson(){try{org.json.JSONObject root=new org.json.JSONObject();org.json.JSONArray rows=new org.json.JSONArray(),dirs=new org.json.JSONArray();Cursor c=getReadableDatabase().rawQuery("SELECT name,value,folder,marked FROM qr ORDER BY id",null);while(c.moveToNext()){org.json.JSONObject o=new org.json.JSONObject();o.put("name",c.getString(0));o.put("value",c.getString(1));o.put("folder",c.getString(2));o.put("marked",c.getInt(3));rows.put(o);}c.close();Cursor f=folders();while(f.moveToNext())dirs.put(f.getString(0));f.close();root.put("format","qrsaver-template-v1");root.put("items",rows);root.put("folders",dirs);return root.toString(2);}catch(Exception e){return "{}";}}
        void importJson(String json)throws Exception{org.json.JSONObject root=new org.json.JSONObject(json);if(!"qrsaver-template-v1".equals(root.optString("format")))throw new Exception("Invalid template");SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{org.json.JSONArray dirs=root.optJSONArray("folders");if(dirs!=null)for(int i=0;i<dirs.length();i++)addFolderPath(dirs.getString(i));org.json.JSONArray rows=root.optJSONArray("items");if(rows!=null)for(int i=0;i<rows.length();i++){org.json.JSONObject o=rows.getJSONObject(i);String v=o.optString("value","");if(!v.isEmpty()){long id=add(o.optString("name","QR"),v,o.optString("folder",""));if(o.optInt("marked",0)==1)setMarked(id,true);}}d.setTransactionSuccessful();}finally{d.endTransaction();}}
        void replaceValue(long id,String v){replaceValue(id,v,"QR_CODE");}
        void replaceValue(long id,String v,String format){Cursor c=getRecord(id);String n="",desc="",old="",oldFormat="QR_CODE";if(c.moveToFirst()){n=c.getString(1);old=c.getString(2);oldFormat=c.getString(5);desc=c.getString(6);}c.close();ContentValues x=new ContentValues();x.put("value",v);x.put("format",format);getWritableDatabase().update("qr",x,"id=?",new String[]{String.valueOf(id)});logHistory(id,"REPLACE",n,desc,old,oldFormat,n,desc,v,format);}
        void delete(long id){Cursor c=getRecord(id);if(c.moveToFirst())logHistory(id,"DELETE",c.getString(1),c.getString(6),c.getString(2),c.getString(5),null,null,null,null);c.close();getWritableDatabase().delete("qr","id=?",new String[]{String.valueOf(id)});}
        void logHistory(long id,String action,String on,String od,String ov,String of,String nn,String nd,String nv,String nf){ContentValues h=new ContentValues();h.put("qr_id",id);h.put("action",action);h.put("old_name",on);h.put("old_description",od);h.put("old_value",ov);h.put("old_format",of);h.put("new_name",nn);h.put("new_description",nd);h.put("new_value",nv);h.put("new_format",nf);h.put("created_at",System.currentTimeMillis());getWritableDatabase().insert("qr_history",null,h);}
        String actionTitle(String a){if("CREATE".equals(a))return "ایجاد";if("EDIT".equals(a))return "ویرایش";if("REPLACE".equals(a))return "جایگزینی";if("DELETE".equals(a))return "حذف";if("RENAME".equals(a))return "تغییر نام";if("MOVE".equals(a))return "انتقال و ویرایش";if("RESTORE".equals(a))return "بازگردانی نسخه";return a;}
        Cursor history(long qrId){if(qrId<0)return getReadableDatabase().rawQuery("SELECT id,qr_id,action,old_name,old_description,old_value,old_format,new_name,new_description,new_value,new_format,created_at FROM qr_history ORDER BY id DESC",null);return getReadableDatabase().rawQuery("SELECT id,qr_id,action,old_name,old_description,old_value,old_format,new_name,new_description,new_value,new_format,created_at FROM qr_history WHERE qr_id=? ORDER BY id DESC",new String[]{String.valueOf(qrId)});}
        Cursor historyEntry(long id){return getReadableDatabase().rawQuery("SELECT id,qr_id,action,old_name,old_description,old_value,old_format,new_name,new_description,new_value,new_format,created_at FROM qr_history WHERE id=?",new String[]{String.valueOf(id)});}
        Cursor getRecord(long id){return getReadableDatabase().rawQuery("SELECT id,name,value,folder,marked,format,description FROM qr WHERE id=?",new String[]{String.valueOf(id)});}
        boolean exists(long id){Cursor c=getRecord(id);boolean yes=c.moveToFirst();c.close();return yes;}
        void restoreOld(long historyId){Cursor h=historyEntry(historyId);if(h.moveToFirst()){long id=h.getLong(1);String n=h.getString(3),desc=h.getString(4),v=h.getString(5),f=h.getString(6);if(v!=null&&!v.isEmpty()&&exists(id))updateRecord(id,n==null?"QR":n,desc==null?"":desc,v,f==null?"QR_CODE":f,"RESTORE");}h.close();}
        Cursor search(String q){return getReadableDatabase().rawQuery("SELECT id,name,value,folder,marked,format,description FROM qr WHERE name LIKE ? OR value LIKE ? OR folder LIKE ? OR description LIKE ? ORDER BY id DESC",new String[]{"%"+q+"%","%"+q+"%","%"+q+"%","%"+q+"%"});}
        int count(){Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM qr",null);c.moveToFirst();int n=c.getInt(0);c.close();return n;}
    }
}