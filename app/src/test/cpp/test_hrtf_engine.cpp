#include "spatial/hrtf_engine.hpp"
#include <algorithm>
#include <cmath>
#include <cstddef>
#include <cstdlib>
#include <iostream>
#include <vector>
using DspMotor::Spatial::HrtfEngine;
static void check(bool condition,const char* message){
 if(!condition){std::cerr<<"FAILED: "<<message<<'\n';std::exit(1);}
}
int main(int argc,char** argv){
 check(argc==2,"SOFA path argument");
 HrtfEngine engine;
 check(engine.init(argv[1]),"SOFA dataset initialization");
 check(engine.ready(),"engine ready");
 check(engine.filterLength()>0,"nonempty HRIR");
 std::vector<float> input(512*2,0.0f),output(input.size(),0.0f);
 input[0]=input[1]=1.0f;
 check(engine.setPosition(0.0f,0.0f),"center direction");
 engine.process(input.data(),output.data(),512);
 bool energy=false;for(float v:output){check(std::isfinite(v),"finite impulse output");if(std::abs(v)>1e-7f)energy=true;}
 check(energy,"impulse produces output");
 check(engine.setPosition(90.0f,0.0f),"right direction");
 engine.process(input.data(),output.data(),512);
 for(float v:output)check(std::isfinite(v),"finite right output");
 check(engine.setPosition(-90.0f,0.0f),"left direction");
 engine.process(input.data(),output.data(),512);
 for(float v:output)check(std::isfinite(v),"finite left output");
 // Fade sürerken art arda gelen her yön kabul edilmeli (kaydırıcı).
 check(engine.setPosition(10.0f,0.0f),"rapid update 1");
 engine.process(input.data(),output.data(),64);
 for(float az=20.0f;az<=80.0f;az+=10.0f)check(engine.setPosition(az,0.0f),"rapid updates");
 check(!engine.setPosition(181.0f,0.0f),"reject invalid azimuth");
 check(!engine.setPosition(0.0f,46.0f),"reject invalid elevation");
 engine.setCrossfade(false);engine.reset();std::fill(input.begin(),input.end(),0.0f);
 engine.process(input.data(),output.data(),512);
 for(float v:output)check(std::abs(v)<1e-7f,"reset clears convolution history");
 // Yön denetimi: +90 sağ kulakta, -90 sol kulakta daha güçlü olmalı.
 for(float az:{90.0f,-90.0f}){
  check(engine.setPosition(az,0.0f),"direction");
  engine.reset();std::fill(input.begin(),input.end(),0.0f);input[0]=input[1]=1.0f;
  engine.process(input.data(),output.data(),512);
  float l=0.0f,r=0.0f;
  for(std::size_t i=0;i<512;++i){l+=output[2*i]*output[2*i];r+=output[2*i+1]*output[2*i+1];}
  check(az>0.0f?r>l:l>r,"left/right orientation");
 }
 std::cout<<"HRTF SOFA load, impulse, steering and reset tests passed\n";
 return 0;
}
