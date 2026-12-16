package fr.weaccess.terrain;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** One authenticated encrypted record per environment. No external storage or backup. */
final class LoginStore {
    private static final String PROVIDER="AndroidKeyStore";
    private final String alias;
    private final AtomicFile file;

    LoginStore(Context context,Environment profile){
        alias="fr.weaccess.terrain.v2."+profile.name();
        file=new AtomicFile(new File(context.getNoBackupFilesDir(),alias+".bin"));
    }
    private KeyStore store()throws Exception{
        KeyStore ks=KeyStore.getInstance(PROVIDER);
        ks.load(null);
        return ks;
    }
    private SecretKey key(boolean create)throws Exception{
        KeyStore ks=store();
        if(ks.containsAlias(alias))return (SecretKey)ks.getKey(alias,null);
        if(!create)throw new KeyStoreException();
        KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,PROVIDER);
        g.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setKeySize(256)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
    static byte[] seal(SecretKey key,String label,String[] data)throws Exception{
        if(data.length!=4)throw new IOException();
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,key);
        c.updateAAD(label.getBytes(StandardCharsets.UTF_8));
        if(c.getIV().length!=12)throw new GeneralSecurityException();
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(bytes)){for(String s:data)out.writeUTF(s);}
        byte[] raw=bytes.toByteArray();
        try{
            bytes.reset();bytes.write(c.getIV());bytes.write(c.doFinal(raw));return bytes.toByteArray();
        }finally{Arrays.fill(raw,(byte)0);}
    }
    static String[] open(SecretKey key,String label,byte[] record)throws Exception{
        if(record.length<28)throw new IOException();
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,record,0,12));
        c.updateAAD(label.getBytes(StandardCharsets.UTF_8));
        byte[] raw=c.doFinal(record,12,record.length-12);
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw))){
            return new String[]{in.readUTF(),in.readUTF(),in.readUTF(),in.readUTF()};
        }finally{Arrays.fill(raw,(byte)0);}
    }
    String[] read()throws Exception{
        if(!file.getBaseFile().exists())return null;
        return open(key(false),alias,file.readFully());
    }
    void save(String[] data)throws Exception{
        byte[] b=seal(key(true),alias,data);
        FileOutputStream out=file.startWrite();
        try{out.write(b);file.finishWrite(out);}
        catch(IOException e){file.failWrite(out);throw e;}
        if(!Arrays.equals(data,read()))throw new IOException();
    }
    void clear()throws Exception{
        file.delete();
        if(file.getBaseFile().exists())throw new IOException();
        KeyStore ks=store();
        if(ks.containsAlias(alias))ks.deleteEntry(alias);
    }
}
