package it.peppecut.audio;

/** FFT complessa radix-2 sul posto. */
public class Fft {
    public final int n; private final float[] cos,sin; private final int[] rev;
    public Fft(int n){
        this.n=n; cos=new float[n/2]; sin=new float[n/2]; rev=new int[n]; int b=Integer.numberOfTrailingZeros(n);
        for(int i=0;i<n/2;i++){ cos[i]=(float)Math.cos(2*Math.PI*i/n); sin[i]=(float)Math.sin(2*Math.PI*i/n); }
        for(int i=0;i<n;i++) rev[i]=Integer.reverse(i)>>>(32-b);
    }
    public void run(float[] re,float[] im,boolean inversa){
        for(int i=0;i<n;i++){ int j=rev[i]; if(j>i){ float t=re[i]; re[i]=re[j]; re[j]=t; t=im[i]; im[i]=im[j]; im[j]=t; } }
        for(int s=2;s<=n;s<<=1){ int h=s>>1,st=n/s;
            for(int i=0;i<n;i+=s) for(int k=0,q=0;k<h;k++,q+=st){
                float c=cos[q],d=inversa?sin[q]:-sin[q]; int a=i+k,b=a+h; float x=re[b]*c-im[b]*d,y=re[b]*d+im[b]*c;
                re[b]=re[a]-x; im[b]=im[a]-y; re[a]+=x; im[a]+=y; } }
        if(inversa){ float k=1f/n; for(int i=0;i<n;i++){ re[i]*=k; im[i]*=k; } }
    }
    public static float[] hann(int n){ float[] w=new float[n]; for(int i=0;i<n;i++) w[i]=(float)(.5-.5*Math.cos(2*Math.PI*i/n)); return w; }
}
