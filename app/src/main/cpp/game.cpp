#include <jni.h>
#include <random>

static const int SEG[9] = {2,0,2,1,0,2,0,2,0};
static const long long LAUNCH = 1798416000000LL; 
static const long long CYCLE = 23000;            


static void odds(long long day, int o[3]) {
  int hot = (day % 2) ? 2 : 0;
  int big = 8 + (int)(day % 5);
  int cold = (100 - big) / 2 - 3;
  o[1] = big; o[hot] = 100 - big - cold; o[2 - hot] = cold;
}
#define FN(t,n) extern "C" JNIEXPORT t JNICALL Java_com_rubywheel_game_GameView_##n
FN(jlong, round)(JNIEnv*, jclass, jlong now) { return (now - LAUNCH) / CYCLE + 1; }
FN(jint, phase)(JNIEnv*, jclass, jlong now) { return (jint)(now % CYCLE); }
FN(jint, type)(JNIEnv*, jclass, jint i) { return SEG[i]; }
FN(jint, percent)(JNIEnv*, jclass, jlong day, jint t) { int o[3]; odds(day, o); return o[t]; }

FN(jint, spin)(JNIEnv*, jclass, jlong day) {
  static std::random_device rd;
  int o[3]; odds(day, o);
  int r = std::uniform_int_distribution<int>(0, 99)(rd);
  int t = r < o[0] ? 0 : (r < o[0] + o[1] ? 1 : 2);
  int list[9], n = 0;
  for (int i = 0; i < 9; i++) if (SEG[i] == t) list[n++] = i;
  return list[std::uniform_int_distribution<int>(0, n - 1)(rd)];
}
FN(jlong, payout)(JNIEnv*, jclass, jint t, jlong bet) { return bet * (t == 1 ? 8 : 2); }
