package com.lyu323.aihub;

import java.io.*;
import java.util.*;

/** 真实读取 GGUF 文件头与元数据，显示模型架构、上下文、参数量等。 */
public final class GgufInfo {
    private static final int T_U8=0,T_I8=1,T_U16=2,T_I16=3,T_U32=4,T_I32=5,T_F32=6,
        T_BOOL=7,T_STR=8,T_ARR=9,T_U64=10,T_I64=11,T_F64=12;

    public static String read(File f) {
        RandomAccessFile r = null;
        try {
            r = new RandomAccessFile(f, "r");
            byte[] m = new byte[4]; r.readFully(m);
            if (!(m[0]=='G'&&m[1]=='G'&&m[2]=='U'&&m[3]=='F'))
                return "不是有效 GGUF 文件（魔数不符），可能被截断或下载未完成";
            int ver = le32(r);
            long nTensors = le64(r), nKv = le64(r);
            StringBuilder b = new StringBuilder();
            b.append("文件：").append(f.getName()).append('\n')
             .append("大小：").append(Downloader.fmt(f.length())).append('\n')
             .append("GGUF 版本：").append(ver).append('\n')
             .append("张量数：").append(nTensors).append("　元数据项：").append(nKv).append('\n');
            Map<String,String> kv = new LinkedHashMap<String,String>();
            long limit = Math.min(nKv, 400);
            for (long i = 0; i < limit; i++) {
                String k = str(r);
                if (k == null) break;
                int t = le32(r);
                if (t == T_STR) { String v = str(r); if (v != null) kv.put(k, v); }
                else if (t == T_ARR) {
                    int et = le32(r); long n = le64(r);
                    if (n < 0 || n > 10000000) break;
                    if (et == T_STR) for (long j=0;j<n;j++) if (str(r)==null) break;
                    else { long sk = n * sizeOf(et); r.seek(r.getFilePointer() + sk); }
                } else kv.put(k, scalar(r, t));
                if (r.getFilePointer() > 8*1024*1024) break;
            }
            String arch = kv.get("general.architecture");
            String name = kv.get("general.name");
            String ctx = null, embd = null, layers = null, par = null, quant = null;
            for (Map.Entry<String,String> e : kv.entrySet()) {
                String k = e.getKey();
                if (k.endsWith(".context_length")) ctx = e.getValue();
                if (k.endsWith(".embedding_length")) embd = e.getValue();
                if (k.endsWith(".block_count")) layers = e.getValue();
                if (k.equals("general.parameter_count")) par = e.getValue();
                if (k.equals("general.quantization_version")) quant = e.getValue();
                if (k.equals("general.file_type")) quant = "file_type=" + e.getValue() + (quant==null?"":" / "+quant);
            }
            b.append("—— 模型信息 ——\n");
            if (name != null) b.append("名称：").append(name).append('\n');
            if (arch != null) b.append("架构：").append(arch).append('\n');
            if (par != null) b.append("参数量：").append(par).append('\n');
            if (ctx != null) b.append("训练上下文：").append(ctx).append('\n');
            if (layers != null) b.append("层数：").append(layers).append('\n');
            if (embd != null) b.append("嵌入维度：").append(embd).append('\n');
            if (quant != null) b.append("量化信息：").append(quant).append('\n');
            String tok = null, bos = null, eos = null;
            for (Map.Entry<String,String> e : kv.entrySet()) {
                if (e.getKey().equals("tokenizer.ggml.model")) tok = e.getValue();
                if (e.getKey().equals("tokenizer.ggml.bos_token_id")) bos = e.getValue();
                if (e.getKey().equals("tokenizer.ggml.eos_token_id")) eos = e.getValue();
            }
            if (tok != null) b.append("分词器：").append(tok).append('\n');
            if (bos!=null || eos!=null) b.append("BOS/EOS：").append(bos).append(" / ").append(eos).append('\n');
            if (name==null && arch==null && ctx==null) b.append("（未读到常见元数据字段，文件可能不完整）\n");
            return b.toString();
        } catch (EOFException e) {
            return "文件不完整（读取到末尾），可能仍在下载或未续传完成";
        } catch (Exception e) {
            return "解析失败：" + e.getClass().getSimpleName() + " " + e.getMessage();
        } finally { if (r != null) try { r.close(); } catch (Exception ignored) {} }
    }

    private static int sizeOf(int t) {
        switch (t) {
            case T_U8: case T_I8: case T_BOOL: return 1;
            case T_U16: case T_I16: return 2;
            case T_U32: case T_I32: case T_F32: return 4;
            case T_U64: case T_I64: case T_F64: return 8;
            default: return 1;
        }
    }
    private static String scalar(RandomAccessFile r, int t) throws IOException {
        switch (t) {
            case T_U8: case T_BOOL: return String.valueOf(r.readUnsignedByte());
            case T_I8: return String.valueOf(r.readByte());
            case T_U16: return String.valueOf(le16(r));
            case T_I16: return String.valueOf((short)le16(r));
            case T_U32: return String.valueOf(le32(r) & 0xFFFFFFFFL);
            case T_I32: return String.valueOf(le32(r));
            case T_F32: return String.valueOf(Float.intBitsToFloat(le32(r)));
            case T_U64: case T_I64: return String.valueOf(le64(r));
            case T_F64: return String.valueOf(Double.longBitsToDouble(le64(r)));
            default: r.skipBytes(sizeOf(t)); return "";
        }
    }
    private static int le16(RandomAccessFile r) throws IOException { return r.read() | (r.read()<<8); }
    private static int le32(RandomAccessFile r) throws IOException {
        return r.read() | (r.read()<<8) | (r.read()<<16) | (r.read()<<24);
    }
    private static long le64(RandomAccessFile r) throws IOException {
        long v = 0;
        for (int i=0;i<8;i++) v |= ((long)(r.read() & 0xFF)) << (8*i);
        return v;
    }
    private static String str(RandomAccessFile r) throws IOException {
        long n = le64(r);
        if (n < 0 || n > 1<<20) return null;
        byte[] b = new byte[(int)n]; r.readFully(b);
        return new String(b, "UTF-8");
    }
    private GgufInfo() {}
}
