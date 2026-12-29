import base64, json, os, pathlib, stat, subprocess, sys, tempfile, unittest
SCRIPT=pathlib.Path(__file__).with_name("configure_firebase.py").resolve()
def cfg(pkg):
    return base64.b64encode(json.dumps({"project_info":{"project_id":"synthetic-test"},"client":[{"client_info":{"android_client_info":{"package_name":pkg}}}]}).encode()).decode()
class ConfigTests(unittest.TestCase):
    def run_variant(self, variant, payload=None, existing=False):
        with tempfile.TemporaryDirectory() as d:
            p=pathlib.Path(d)/"app";p.mkdir()
            var="DAF_FIREBASE_DEBUG_CONFIG_B64" if variant=="debug" else "DAF_FIREBASE_CONFIG_B64"
            env=os.environ.copy();env.pop(var,None)
            if payload is not None:env[var]=payload
            if existing:(p/"google-services.json").write_text("not real")
            q=subprocess.run([sys.executable,str(SCRIPT),variant],cwd=d,env=env,capture_output=True,text=True)
            result=q.returncode,(p/"google-services.json").exists()
            if q.returncode==0 and payload:self.assertEqual(stat.S_IMODE((p/"google-services.json").stat().st_mode),0o600)
            return result
    def test_absent(self):self.assertEqual(self.run_variant("release"),(0,False))
    def test_debug(self):self.assertEqual(self.run_variant("debug",cfg("tm.dafcargo.asia.debug")),(0,True))
    def test_release(self):self.assertEqual(self.run_variant("release",cfg("tm.dafcargo.asia")),(0,True))
    def test_wrong_package(self):self.assertEqual(self.run_variant("release",cfg("tm.dafcargo.asia.debug")),(1,False))
    def test_malformed(self):self.assertEqual(self.run_variant("release","malformed======"),(1,False))
    def test_preexisting(self):self.assertEqual(self.run_variant("release",existing=True),(1,True))
if __name__=="__main__":unittest.main()
