#include "mp3_encoder.h"
#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <stdint.h>
typedef struct { jwvd_mp3 *encoder; FILE *file; int channels; } context;
static int sink(const uint8_t *p,size_t n,void *opaque){context *c=opaque;return fwrite(p,1,n,c->file)==n?0:-1;}
JNIEXPORT jlong JNICALL Java_org_jwvd_portability_qa_Mp3Audio_open(JNIEnv *env,jclass cls,jstring path,jint hz,jint ch,jint rate) {
    (void)cls;
    if(!path)return 0;
    const char *name=(*env)->GetStringUTFChars(env,path,0);if(!name)return 0;
    context *c=calloc(1,sizeof *c);
    if(c){c->file=fopen(name,"wb");c->channels=ch;}
    (*env)->ReleaseStringUTFChars(env,path,name);
    if(!c||!c->file){free(c);return 0;}
    c->encoder=jwvd_mp3_create(hz,ch,rate,sink,c);
    if(!c->encoder){fclose(c->file);free(c);return 0;}
    return (jlong)(intptr_t)c;
}
JNIEXPORT jint JNICALL Java_org_jwvd_portability_qa_Mp3Audio_write(JNIEnv *env,jclass cls,jlong h,jshortArray pcm,jint frames){
    (void)cls;context *c=(context *)(intptr_t)h;
    if(!c||!pcm||frames<=0||frames>4096||(*env)->GetArrayLength(env,pcm)<frames*c->channels)return -1;
    jshort *samples=(*env)->GetShortArrayElements(env,pcm,0);if(!samples)return -1;
    int rc=jwvd_mp3_write(c->encoder,samples,(size_t)frames);
    (*env)->ReleaseShortArrayElements(env,pcm,samples,JNI_ABORT);return rc;
}
JNIEXPORT jint JNICALL Java_org_jwvd_portability_qa_Mp3Audio_finish(JNIEnv *env,jclass cls,jlong h){
    (void)env;(void)cls;context *c=(context *)(intptr_t)h;if(!c||!c->file)return -1;
    int rc=jwvd_mp3_finish(c->encoder);if(fclose(c->file)!=0)rc=-1;c->file=NULL;return rc;
}
JNIEXPORT void JNICALL Java_org_jwvd_portability_qa_Mp3Audio_close(JNIEnv *env,jclass cls,jlong h){
    (void)env;(void)cls;context *c=(context *)(intptr_t)h;if(!c)return;
    jwvd_mp3_destroy(c->encoder);if(c->file)fclose(c->file);free(c);
}
