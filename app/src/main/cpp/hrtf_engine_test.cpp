#include "spatial/hrtf_engine.cpp"
#include <cassert>
#include <cmath>
#include <cstdio>
#include <fstream>
#include <string>
#include <vector>
using DspMotor::Spatial::HrtfEngine;
static void writeDataset(const std::string& path) {
 std::ofstream f(path,std::ios::binary); const char magic[8]={'H','R','T','F','1',0,0,0};
 std::uint32_t rate=48000,count=4,taps=8;f.write(magic,8);f.write((char*)&rate,4);f.write((char*)&count,4);f.write((char*)&taps,4);
 const float az[4]={-90,0,90,180};
 for(float a:az){float el=0;f.write((char*)&a,4);f.write((char*)&el,4);float l[8]={1,0,0,0,0,0,0,0};float r[8]={1,0,0,0,0,0,0,0};if(a<0)l[0]=.5f;if(a>0)r[0]=.5f;f.write((char*)l,sizeof(l));f.write((char*)r,sizeof(r));}
}
int main(){
 const std::string path="/tmp/hrtf_engine_test.bin";writeDataset(path);
 HrtfEngine e;assert(e.init(path));assert(e.ready());assert(e.sampleRate()==48000);assert(e.tapCount()==8);
 float in[16]={1,1,0,0,0,0,0,0,0,0,0,0,0,0,0,0},out[16]{};
 e.process(in,out,8,0,0);assert(std::isfinite(out[0])&&std::isfinite(out[1]));
 e.setDirection(90,0);e.reset();e.process(in,out,8,90,0);assert(std::isfinite(out[0]));
 e.setCrossfade(false);e.setDirection(-90,0);e.process(in,out,8,-90,0);
 HrtfEngine invalid;assert(!invalid.init(path+".missing"));
 std::remove(path.c_str());puts("HRTF ENGINE TESTS PASSED");
}
