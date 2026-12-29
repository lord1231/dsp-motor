#include "hrtf_engine.hpp"
#include <algorithm>
#include <cmath>
#include <cstring>
#include <fstream>
#include <limits>
#include <utility>
namespace DspMotor::Spatial {
namespace { template<class T> bool read(std::ifstream& f,T& v){return bool(f.read(reinterpret_cast<char*>(&v),sizeof(T)));} }
bool HrtfEngine::init(const std::string& path){
 ready_=false; std::ifstream f(path,std::ios::binary); if(!f)return false;
 char magic[8]{}; std::uint32_t rate=0,count=0,taps=0;
 if(!f.read(magic,8)||std::memcmp(magic,"HRTF1",5)!=0||!read(f,rate)||!read(f,count)||!read(f,taps))return false;
 if(rate<8000||rate>192000||count==0||count>kMaxMeasurements||taps==0||taps>kMaxTaps)return false;
 std::vector<Measurement> loaded; loaded.reserve(count);
 for(std::uint32_t n=0;n<count;++n){
  Measurement m; if(!read(f,m.azimuth)||!read(f,m.elevation)||!std::isfinite(m.azimuth)||!std::isfinite(m.elevation))return false;
  m.filter.left.resize(taps);m.filter.right.resize(taps);
  if(!f.read(reinterpret_cast<char*>(m.filter.left.data()),taps*4)||!f.read(reinterpret_cast<char*>(m.filter.right.data()),taps*4))return false;
  for(float x:m.filter.left)if(!std::isfinite(x))return false;
  for(float x:m.filter.right)if(!std::isfinite(x))return false;
  loaded.emplace_back(std::move(m));
 }
 char extra; if(f.read(&extra,1))return false;
 hrirMap_=std::move(loaded);sampleRate_=rate;tapCount_=taps;history_.assign(taps,0);
 active_.left.assign(taps,0);active_.right.assign(taps,0);previous_=active_;
 writePosition_=crossfadePosition_=0;filterSelected_=false;ready_=true;
 return selectFilter(0,0);
}
float HrtfEngine::wrapAzimuth(float a) noexcept{float x=std::fmod(a+180,360);if(x<0)x+=360;return x-180;}
float HrtfEngine::angularDistance(float a,float b) noexcept{return std::abs(wrapAzimuth(a-b));}
bool HrtfEngine::selectFilter(float az,float el){
 if(!ready_||!std::isfinite(az)||!std::isfinite(el))return false;
 const float target=wrapAzimuth(az);float elevDist=std::numeric_limits<float>::max();
 for(const auto&m:hrirMap_)elevDist=std::min(elevDist,std::abs(m.elevation-el));
 const Measurement *a=nullptr,*b=nullptr;float da=1e30f,db=1e30f;
 for(const auto&m:hrirMap_){if(std::abs(std::abs(m.elevation-el)-elevDist)>1e-4f)continue;
  float d=angularDistance(m.azimuth,target);if(d<da){b=a;db=da;a=&m;da=d;}else if(d<db){b=&m;db=d;}}
 if(!a)return false;
 HrirFilter next;next.left.resize(tapCount_);next.right.resize(tapCount_);
 if(!b||da<1e-5f)next=a->filter;else{
  float wa=(1/std::max(da,1e-5f))/(1/std::max(da,1e-5f)+1/std::max(db,1e-5f));
  for(size_t i=0;i<tapCount_;++i){next.left[i]=wa*a->filter.left[i]+(1-wa)*b->filter.left[i];next.right[i]=wa*a->filter.right[i]+(1-wa)*b->filter.right[i];}}
 if(filterSelected_&&crossfade_){previous_=active_;crossfadePosition_=0;}else{previous_=next;crossfadePosition_=crossfadeLength_;}
 active_=std::move(next);filterSelected_=true;prevAzimuth_=target;prevElevation_=el;return true;
}
void HrtfEngine::setDirection(float az,float el){selectFilter(az,el);}
void HrtfEngine::convolve(float x,float& l,float& r) noexcept{
 history_[writePosition_]=x;l=r=0;float ol=0,orr=0;size_t p=writePosition_;
 for(size_t i=0;i<tapCount_;++i){float v=history_[p];l+=active_.left[i]*v;r+=active_.right[i]*v;
  if(crossfadePosition_<crossfadeLength_){ol+=previous_.left[i]*v;orr+=previous_.right[i]*v;}p=p? p-1:tapCount_-1;}
 if(crossfadePosition_<crossfadeLength_){float t=float(crossfadePosition_+1)/float(crossfadeLength_);l=ol*(1-t)+l*t;r=orr*(1-t)+r*t;++crossfadePosition_;}
 if(++writePosition_==tapCount_)writePosition_=0;
}
void HrtfEngine::process(const float* in,float*out,size_t frames,float az,float el) noexcept{
 if(!in||!out||!ready_)return;
 // Direction selection is performed by setDirection() on the control thread.
 (void)az;(void)el;
 for(size_t i=0;i<frames;++i){float m=.5f*(in[2*i]+in[2*i+1]),l=0,r=0;convolve(m,l,r);out[2*i]=l;out[2*i+1]=r;}
}
void HrtfEngine::reset() noexcept{std::fill(history_.begin(),history_.end(),0);writePosition_=0;crossfadePosition_=crossfadeLength_;}
} // namespace DspMotor::Spatial
