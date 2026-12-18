package com.truedetector.sharefixture;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.net.Uri;
import java.io.FileNotFoundException;
import java.io.IOException;

public final class FixtureProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){return "audio/ogg";}
    @Override public AssetFileDescriptor openAssetFile(Uri uri,String mode)throws FileNotFoundException{
        String path=uri.getPath();
        if(!"r".equals(mode)||!("/deny/sample.opus".equals(path)||"/extra/sample.opus".equals(path)||"/clip/sample.opus".equals(path)))throw new FileNotFoundException();
        try{return getContext().getAssets().openFd("sample.opus");}
        catch(IOException e){throw new FileNotFoundException("Missing synthetic fixture");}
    }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
