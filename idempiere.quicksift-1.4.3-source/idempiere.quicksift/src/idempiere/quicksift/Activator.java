package idempiere.quicksift;

import java.util.logging.Level;
import java.util.logging.Logger;

import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;
import org.zkoss.zk.ui.WebApp;
import org.zkoss.zk.ui.WebApps;

/** Registers SiftLifeCycle with ZK once the web app is ready. */
public class Activator implements BundleActivator {

	private static final Logger log = Logger.getLogger(Activator.class.getName());
	private static volatile boolean registered = false;
	private volatile Thread waiter;

	@Override
	public void start(BundleContext context) {
		if (tryRegister()) return;
		waiter = new Thread(() -> {
			try {
				for (int i = 0; i < 900 && !registered; i++) {
					if (tryRegister()) break;
					Thread.sleep(2000);
				}
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}, "quicksift-registrar");
		waiter.setDaemon(true);
		waiter.start();
	}

	private static synchronized boolean tryRegister() {
		if (registered) return true;
		try {
			WebApp app = WebApps.getCurrent();
			if (app == null) return false;
			app.getConfiguration().addListener(SiftLifeCycle.class);
			registered = true;
			log.info("QuickSift active");
			Thread t = new Thread(AutoSetup::run, "quicksift-setup");
			t.setDaemon(true);
			t.start();
			return true;
		} catch (Throwable t) {
			log.log(Level.WARNING, "QuickSift: failed to register", t);
			return false;
		}
	}

	@Override
	public void stop(BundleContext context) {
		Thread w = waiter;
		if (w != null) w.interrupt();
		synchronized (Activator.class) {
			if (!registered) return;
			try {
				WebApp app = WebApps.getCurrent();
				if (app != null) app.getConfiguration().removeListener(SiftLifeCycle.class);
			} catch (Throwable t) {
				log.log(Level.WARNING, "QuickSift: failed to unregister", t);
			}
			registered = false;
		}
	}
}
