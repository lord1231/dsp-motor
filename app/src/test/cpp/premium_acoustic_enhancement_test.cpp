#include "premium_acoustic_enhancement.h"
#include <cassert>
#include <cmath>
#include <iostream>
using sonic::premium_audio::AcousticEnhancer;
static bool near(float a,float b,float t=1.0e-5f){return std::abs(a-b)<=t;}
int main(){
 AcousticEnhancer enhancer(48000);
 for(int i=0;i<32;++i){const float x=(i-16)*0.025f;assert(near(enhancer.process(x),x));}
 assert(enhancer.configure(5000.0f,3.0f,0.0f)); enhancer.reset();
 for(int i=0;i<64;++i){const float x=0.4f*std::sin(0.13f*i);assert(near(enhancer.process(x),x,2.0e-5f));}
 assert(enhancer.configure(4000.0f,3.0f,0.4f)); bool changed=false;
 for(int i=0;i<512;++i){const float x=0.7f*std::sin(1.1f*i);const float y=enhancer.process(x);assert(std::isfinite(y));if(std::abs(y-x)>1.0e-4f)changed=true;}
 assert(changed);
 assert(enhancer.configure(4000.0f,0.0f,0.0f,0.5f));assert(near(enhancer.process(0.6f),0.3f));
 assert(enhancer.setSampleRate(96000));assert(enhancer.sampleRate()==96000);
 assert(!enhancer.setSampleRate(7999));assert(!enhancer.setSampleRate(192001));
 assert(!enhancer.configure(1000,1,0.2f));assert(!enhancer.configure(13000,1,0.2f));
 assert(!enhancer.configure(5000,-0.1f,0.2f));assert(!enhancer.configure(5000,4.1f,0.2f));
 assert(!enhancer.configure(5000,1,0.6f));assert(!enhancer.configure(5000,1,0.2f,2.1f));
 assert(!enhancer.configure(NAN,1,0.2f));assert(near(enhancer.cutoffHz(),4000));
 assert(near(enhancer.drive(),0.0f));assert(near(enhancer.mix(),0.0f));
 assert(near(enhancer.process(NAN),0));assert(near(enhancer.process(0),0));
 std::cout<<"Premium Audio acoustic enhancement tests passed\n";return 0;
}
