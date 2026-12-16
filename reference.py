"""Rebuild fixed 16 kHz filter coefficients and VAD positions with visqol-python 3.8.0."""
from pathlib import Path
import numpy as np
from visqol.gammatone import make_erb_filters
from visqol.patch_creator import VadPatchCreator
from visqol.analysis_window import AnalysisWindow
from visqol.audio_utils import AudioSignal
import visqol, shutil
base=Path(__file__).parent/"src/main/assets"
shutil.copy(next((Path(visqol.__file__).parent/"model").glob("*.tflite")),base/"speech.tflite")
c=make_erb_filters(16000,21,50,8000).filter_coeffs[:,::-1].T
assert np.all(c[:,5]==0)
c.astype(">f8").tofile(base/"filters.dat")
for d in ["desc","mont"]:
 x=np.fromfile(base/(d+".pcm"),"<i2")/32768.
 idx=VadPatchCreator(20).create_ref_patch_indices(np.zeros((21,1+(len(x)-1280)//320)),AudioSignal(x,16000),AnalysisWindow(16000))
 print(d,len(x),idx)
 np.array(idx,dtype=">i4").tofile(base/(d+".vad"))
