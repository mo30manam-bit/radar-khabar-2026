package ir.chosenone.qrsaver;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.database.*;
import android.database.sqlite.*;
import android.graphics.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import android.text.*;
import android.graphics.drawable.GradientDrawable;
import java.io.*;
import java.util.*;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;

public class MainActivity extends Activity {
    DB db; LinearLayout list; EditText search; long replaceId=-1;
    final int bg=0xff0b1220, panel=0xff15243a, panel2=0xff1b304c, ink=0xfff1f7ff, muted=0xff9bb0c9, blue=0xff42c8ff, cyan=0xff16e0c2;
    static final int CAMERA_REQ=77;

    @Override public void onCreate(Bundle b) { super.onCreate(b); getWindow().setStatusBarColor(bg); getWindow().setNavigationBarColor(bg); db=new DB(this); build(); }
    GradientDrawable rounded(int color,int r){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(r);return d;}
    TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.RIGHT);t.setTextDirection(View.TEXT_DIRECTION_RTL);return t;}
    Button btn(String s, boolean primary){Button b=new Button(this);b.setText(s);b.setTextColor(primary?0xff061525:ink);b.setTextSize(14);b.setAllCaps(false);b.setTypeface(null,1);b.setPadding(12,8,12,8);b.setBackground(rounded(primary?blue:panel2,18));return b;}
    void build(){
        ScrollView root=new ScrollView(this);root.setFillViewport(true);root.setBackgroundColor(bg);
        LinearLayout page=new LinearLayout(this);page.setOrientation(1);page.setPadding(18,18,18,24);root.addView(page);
        LinearLayout hero=new LinearLayout(this);hero.setOrientation(1);hero.setGravity(Gravity.CENTER);hero.setPadding(18,20,18,22);hero.setBackground(rounded(panel,26));
        TextView mark=label("▦",48,blue);mark.setGravity(Gravity.CENTER);mark.setTypeface(null,1);hero.addView(mark);
        TextView title=label("کیوآر من",27,ink);title.setGravity(Gravity.CENTER);title.setTypeface(null,1);hero.addView(title);
        TextView sub=label("آرشیو هوشمند کدهای QR",13,muted);sub.setGravity(Gravity.CENTER);hero.addView(sub);page.addView(hero);
        LinearLayout actions=new LinearLayout(this);actions.setOrientation(1);actions.setPadding(14,14,14,14);actions.setBackground(rounded(panel,22));
        TextView actionsTitle=label("منوی اصلی",17,ink);actionsTitle.setTypeface(null,1);actions.addView(actionsTitle);
        TextView actionsHint=label("افزودن QR به آرشیو",12,muted);LinearLayout.LayoutParams hintp=new LinearLayout.LayoutParams(-1,-2);hintp.topMargin=3;hintp.bottomMargin=10;actions.addView(actionsHint,hintp);
        Button scan=btn("اسکن با دوربین",true);scan.setOnClickListener(v->startScan());actions.addView(scan,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout row=new LinearLayout(this);row.setOrientation(0);row.setPadding(0,8,0,0);
        Button image=btn("ورود از تصویر",false);image.setOnClickListener(v->pickImage());LinearLayout.LayoutParams half=new LinearLayout.LayoutParams(0,-2,1);half.rightMargin=5;row.addView(image,half);
        Button folder=btn("ورود از پوشه",false);folder.setOnClickListener(v->pickFolder());LinearLayout.LayoutParams half2=new LinearLayout.LayoutParams(0,-2,1);half2.leftMargin=5;row.addView(folder,half2);actions.addView(row);
        LinearLayout.LayoutParams actionp=new LinearLayout.LayoutParams(-1,-2);actionp.topMargin=18;page.addView(actions,actionp);
        TextView savedTitle=label("کدهای ذخیره‌شده",18,ink);savedTitle.setTypeface(null,1);LinearLayout.LayoutParams st=new LinearLayout.LayoutParams(-1,-2);st.topMargin=24;st.bottomMargin=10;page.addView(savedTitle,st);
        search=new EditText(this);search.setSingleLine(true);search.setTextColor(ink);search.setHintTextColor(muted);search.setHint("جست‌وجو در نام، محتوا یا پوشه");search.setTextSize(14);search.setPadding(16,12,16,12);search.setBackground(rounded(panel,16));page.addView(search,new LinearLayout.LayoutParams(-1,-2));
        list=new LinearLayout(this);list.setOrientation(1);list.setPadding(0,14,0,0);page.addView(list,new LinearLayout.LayoutParams(-1,-2));
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){refresh();}public void afterTextChanged(Editable e){}});
        setContentView(root);refresh();
    }
    void startScan(){
        if(android.os.Build.VERSION.SDK_INT>=23 && checkSelfPermission(android.Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.CAMERA},CAMERA_REQ);return;}
        try { IntentIntegrator i=new IntentIntegrator(this);i.setCaptureActivity(QRScanActivity.class);i.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE);i.setPrompt("کد QR را مقابل دوربین بگیرید");i.setBeepEnabled(false);i.setOrientationLocked(false);i.initiateScan(); }
        catch(Exception e){toast("اسکنر اجرا نشد: "+e.getMessage());}
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){super.onRequestPermissionsResult(requestCode,permissions,grantResults);if(requestCode==CAMERA_REQ){if(grantResults.length>0&&grantResults[0]==PackageManager.PERMISSION_GRANTED)startScan();else new AlertDialog.Builder(this).setTitle("دسترسی دوربین لازم است").setMessage("برای اسکن QR، مجوز دوربین را از تنظیمات برنامه فعال کن.").setPositiveButton("متوجه شدم",null).show();}}
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        IntentResult result=IntentIntegrator.parseActivityResult(requestCode,resultCode,data);
        if(result!=null && result.getContents()!=null) { acceptValue(result.getContents()); return; }
        if(resultCode==RESULT_OK && data!=null && data.getData()!=null) { if(requestCode==10) importImage(data.getData(),""); else if(requestCode==11) importTree(data.getData()); }
    }
    void acceptValue(String value){
        if(replaceId>=0){db.replaceValue(replaceId,value);replaceId=-1;refresh();toast("QR جایگزین شد؛ نام و پوشه حفظ شدند");return;}
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("نام دلخواه QR");
        new AlertDialog.Builder(this).setTitle("ذخیره QR").setMessage(value).setView(name).setNegativeButton("انصراف",null).setPositiveButton("ذخیره",(d,w)->{String n=name.getText().toString().trim();if(n.isEmpty())n="QR "+System.currentTimeMillis();db.add(n,value,"");refresh();toast("QR ذخیره شد");}).show();
    }
    void pickImage(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,10);}
    void pickFolder(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);startActivityForResult(i,11);}
    void importImage(Uri uri,String folder){
        try{
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            try(InputStream probe=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(probe,null,bounds);}
            int sample=1;while(Math.max(bounds.outWidth/sample,bounds.outHeight/sample)>3600)sample*=2;
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=sample;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
            Bitmap bitmap;try(InputStream in=getContentResolver().openInputStream(uri)){bitmap=BitmapFactory.decodeStream(in,null,opts);}
            if(bitmap==null)throw new Exception("تصویر قابل خواندن نیست");
            Result result=decodeQrFromImage(bitmap);
            bitmap.recycle();
            if(result==null)throw new Exception("QR پیدا نشد");
            String n=displayName(uri);if(n.lastIndexOf('.')>0)n=n.substring(0,n.lastIndexOf('.'));
            db.add(n,result.getText(),folder);refresh();toast("وارد شد: "+n);
        }catch(OutOfMemoryError e){System.gc();toast("حجم تصویر بیش از توان پردازش گوشی است");}
        catch(Exception e){toast("QR در تصویر پیدا نشد؛ تصویر واضح‌تر یا برش نزدیک‌تر را امتحان کن");}
    }
    Result decodeQrFromImage(Bitmap source){
        ArrayList<Bitmap> candidates=new ArrayList<>();
        candidates.add(source);
        int w=source.getWidth(),h=source.getHeight();
        // Overlapping regions help when the QR occupies only a small part of a larger photo.
        if(w>=240&&h>=240){
            int cw=(int)(w*0.68f),ch=(int)(h*0.68f);
            candidates.add(Bitmap.createBitmap(source,(w-cw)/2,(h-ch)/2,cw,ch));
            int hw=w/2,hh=h/2;
            candidates.add(Bitmap.createBitmap(source,0,0,hw,hh));
            candidates.add(Bitmap.createBitmap(source,w-hw,0,hw,hh));
            candidates.add(Bitmap.createBitmap(source,0,h-hh,hw,hh));
            candidates.add(Bitmap.createBitmap(source,w-hw,h-hh,hw,hh));
        }
        Result found=null;
        for(Bitmap candidate:candidates){
            found=tryDecodeBitmap(candidate,false);if(found==null)found=tryDecodeBitmap(candidate,true);
            if(found!=null)break;
            if(candidate!=source&&!candidate.isRecycled())candidate.recycle();
        }
        for(Bitmap candidate:candidates)if(candidate!=source&&!candidate.isRecycled())candidate.recycle();
        return found;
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
        hints.put(DecodeHintType.POSSIBLE_FORMATS,Collections.singletonList(BarcodeFormat.QR_CODE));
        hints.put(DecodeHintType.TRY_HARDER,Boolean.TRUE);
        hints.put(DecodeHintType.ALSO_INVERTED,Boolean.TRUE);
        for(int pass=0;pass<4;pass++){
            LuminanceSource src=(pass==1||pass==3)?luminance.invert():luminance;
            Binarizer bin=(pass<2)?new HybridBinarizer(src):new GlobalHistogramBinarizer(src);
            try{MultiFormatReader reader=new MultiFormatReader();reader.setHints(hints);return reader.decodeWithState(new BinaryBitmap(bin));}
            catch(NotFoundException e){}catch(ChecksumException e){}catch(FormatException e){}
        }
        return null;
    }
    String displayName(Uri u){String n="QR";try(Cursor c=getContentResolver().query(u,null,null,null,null)){if(c!=null&&c.moveToFirst()){int x=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(x>=0)n=c.getString(x);}}catch(Exception e){}return n;}
    void importTree(Uri tree){try{getContentResolver().takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception e){}int n=walk(tree,DocumentsContract.getTreeDocumentId(tree),"");refresh();toast(n+" تصویر QR وارد شد");}
    int walk(Uri tree,String docId,String parent){int count=0;Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,docId);try(Cursor c=getContentResolver().query(children,new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE},null,null,null)){while(c!=null&&c.moveToNext()){String id=c.getString(0),name=c.getString(1),mime=c.getString(2);if(DocumentsContract.Document.MIME_TYPE_DIR.equals(mime))count+=walk(tree,id,parent.isEmpty()?name:parent+"/"+name);else if(mime!=null&&mime.startsWith("image/")){int before=db.count();Uri u=DocumentsContract.buildDocumentUriUsingTree(tree,id);importImage(u,parent);if(db.count()>before)count++;}}}catch(Exception e){}return count;}
    void refresh(){
        if(list==null)return;list.removeAllViews();Cursor c=db.search(search==null?"":search.getText().toString());
        if(c.getCount()==0){TextView empty=label("هنوز کدی ذخیره نشده است.\nبرای شروع، QR را اسکن یا از تصویر وارد کن.",14,muted);empty.setGravity(Gravity.CENTER);empty.setPadding(18,30,18,30);empty.setBackground(rounded(panel,18));list.addView(empty);}
        while(c.moveToNext()){
            long id=c.getLong(0);String name=c.getString(1),value=c.getString(2),folder=c.getString(3);
            LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(15,14,15,12);card.setBackground(rounded(panel,18));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=10;list.addView(card,lp);
            TextView nm=label("▦  "+name,17,ink);nm.setTypeface(null,1);card.addView(nm);
            if(!folder.isEmpty())card.addView(label("پوشه: "+folder,12,cyan));
            TextView val=label(value,12,muted);val.setMaxLines(2);val.setPadding(0,7,0,5);card.addView(val);
            LinearLayout actions=new LinearLayout(this);actions.setGravity(Gravity.RIGHT);
            Button copy=small("کپی");copy.setOnClickListener(v->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("QR",value));toast("کپی شد");});actions.addView(copy);
            Button rep=small("جایگزینی");rep.setOnClickListener(v->new AlertDialog.Builder(this).setMessage("QR جدید را اسکن کن؛ نام و پوشه قبلی حفظ می‌شوند.").setNegativeButton("انصراف",null).setPositiveButton("شروع اسکن",(d,w)->{replaceId=id;startScan();}).show());actions.addView(rep);
            Button del=small("حذف");del.setOnClickListener(v->new AlertDialog.Builder(this).setMessage("این QR حذف شود؟").setNegativeButton("انصراف",null).setPositiveButton("حذف",(d,w)->{db.delete(id);refresh();}).show());actions.addView(del);card.addView(actions);
        }c.close();
    }
    Button small(String s){Button b=new Button(this);b.setText(s);b.setTextSize(11);b.setTextColor(blue);b.setAllCaps(false);b.setBackgroundColor(0x00000000);return b;}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    static class DB extends SQLiteOpenHelper{
        DB(Context c){super(c,"qrsaver.db",null,1);}
        public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE qr(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,value TEXT NOT NULL,folder TEXT NOT NULL DEFAULT '')");}
        public void onUpgrade(SQLiteDatabase d,int oldV,int newV){}
        void add(String n,String v,String f){ContentValues x=new ContentValues();x.put("name",n);x.put("value",v);x.put("folder",f);getWritableDatabase().insert("qr",null,x);}
        void replaceValue(long id,String v){ContentValues x=new ContentValues();x.put("value",v);getWritableDatabase().update("qr",x,"id=?",new String[]{String.valueOf(id)});}
        void delete(long id){getWritableDatabase().delete("qr","id=?",new String[]{String.valueOf(id)});}
        Cursor search(String q){return getReadableDatabase().rawQuery("SELECT id,name,value,folder FROM qr WHERE name LIKE ? OR value LIKE ? OR folder LIKE ? ORDER BY id DESC",new String[]{"%"+q+"%","%"+q+"%","%"+q+"%"});}
        int count(){Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM qr",null);c.moveToFirst();int n=c.getInt(0);c.close();return n;}
    }
}