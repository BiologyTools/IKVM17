using Microsoft.VisualStudio.TestTools.UnitTesting;

namespace IKVM.Tests.Java.java.lang.invoke
{

    using IKVM.Runtime;

    [TestClass]
    public class MethodHandleTests
    {

        [TestMethod]
        public void InvokeExactFallbackUsesCachedDelegate()
        {
            var handle = global::java.lang.invoke.MethodHandles.constant(typeof(string), "cached");
            var cached = ByteCodeHelper.GetDelegateForInvokeExact<MH<string>>(handle);

            var fromFallback = JVM.Context.MethodHandleUtil.GetDelegateForInvokeExact<MH<string>>(handle);

            Assert.AreSame(cached, fromFallback);
            Assert.AreEqual("cached", fromFallback());
        }

    }

}
