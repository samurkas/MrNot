package app.katman.notes;

/** Telefondaki modeli çalıştıran kitaplığın (llama.cpp) Java yüzü. Yalnızca AskService'in ayrı sürecinde kullanılır. */
final class AskLlama {
    /** Okuma ilerledikçe yüzde bildirir. */
    interface Step{void at(int percent);}
    private AskLlama(){}
    static native boolean ready();
    static native long open(String path,int context,int threads,boolean roomy);
    static native void stop(long engine);
    static native void close(long engine);
    /** Durdurulursa null döner. */
    static native byte[] complete(long engine,byte[] head,byte[] input,byte[] tail,byte[] grammar,String root,int max,String state,Step step);
}
