package ir.chosenone.qrsaver;

import android.util.Base64;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

/** Offline QR transport for QC BANK .qcbak archives.
 * Payload: QCBANKQR1|transferId|index|count|sha256|base64Chunk
 */
public final class QrBackupProtocol {
    public static final int DEFAULT_CHUNK_BYTES = 1200;
    private static final String PREFIX = "QCBANKQR1";
    private QrBackupProtocol() {}

    public static final class Part {
        public final String transferId, sha256;
        public final int index, count;
        public final byte[] data;
        Part(String id,int i,int n,String hash,byte[] bytes){transferId=id;index=i;count=n;sha256=hash;data=bytes;}
    }

    public static List<String> splitFile(File archive, int chunkBytes) throws Exception {
        if(chunkBytes<256 || chunkBytes>1800) throw new IllegalArgumentException("اندازه قطعه نامعتبر است");
        byte[] bytes=readAll(archive);
        if(bytes.length==0) throw new IOException("فایل بکاپ خالی است");
        String id=UUID.randomUUID().toString().replace("-","");
        String hash=sha256(bytes);
        int count=(bytes.length+chunkBytes-1)/chunkBytes;
        List<String> result=new ArrayList<>(count);
        for(int i=0;i<count;i++){
            int offset=i*chunkBytes, length=Math.min(chunkBytes,bytes.length-offset);
            byte[] chunk=Arrays.copyOfRange(bytes,offset,offset+length);
            result.add(PREFIX+"|"+id+"|"+i+"|"+count+"|"+hash+"|"+Base64.encodeToString(chunk,Base64.NO_WRAP));
        }
        return result;
    }

    public static Part parse(String payload) throws Exception {
        String[] f=payload.split("\\|",-1);
        if(f.length!=6 || !PREFIX.equals(f[0])) throw new IOException("این QR متعلق به انتقال بکاپ QC BANK نیست");
        if(!f[1].matches("[0-9a-fA-F]{32}") || !f[2].matches("[0-9]+") || !f[3].matches("[0-9]+") ||
           !f[4].matches("[0-9a-fA-F]{64}")) throw new IOException("اطلاعات قطعه QR معتبر نیست");
        int index=Integer.parseInt(f[2]), count=Integer.parseInt(f[3]);
        if(count<1 || count>100000 || index<0 || index>=count) throw new IOException("شماره قطعه QR نامعتبر است");
        byte[] data;
        try{data=Base64.decode(f[5],Base64.DEFAULT);}catch(Exception e){throw new IOException("محتوای قطعه QR خراب است",e);}
        if(data.length==0 || data.length>1800) throw new IOException("اندازه قطعه QR غیرمجاز است");
        return new Part(f[1],index,count,f[4].toLowerCase(Locale.ROOT),data);
    }

    public static byte[] assemble(Collection<String> payloads) throws Exception {
        Map<Integer,Part> parts=new HashMap<>();
        String id=null, hash=null; int count=-1;
        for(String payload:payloads){
            Part p=parse(payload);
            if(id==null){id=p.transferId;hash=p.sha256;count=p.count;}
            if(!id.equals(p.transferId)||!hash.equals(p.sha256)||count!=p.count)
                throw new IOException("QRها متعلق به چند انتقال متفاوت هستند");
            parts.putIfAbsent(p.index,p);
        }
        if(count<1 || parts.size()!=count) throw new IOException("انتقال ناقص است؛ "+parts.size()+" از "+Math.max(count,0)+" قطعه دریافت شده");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        for(int i=0;i<count;i++){Part p=parts.get(i);if(p==null)throw new IOException("قطعه شماره "+(i+1)+" دریافت نشده است");out.write(p.data);}
        byte[] archive=out.toByteArray();
        if(!hash.equals(sha256(archive))) throw new IOException("هش فایل بازسازی‌شده معتبر نیست؛ بکاپ پذیرفته نشد");
        return archive;
    }

    private static byte[] readAll(File f)throws IOException{
        try(InputStream in=new BufferedInputStream(new FileInputStream(f));ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toByteArray();
        }
    }
    private static String sha256(byte[] bytes)throws Exception{
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder s=new StringBuilder(64);for(byte b:digest)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
    }
}
