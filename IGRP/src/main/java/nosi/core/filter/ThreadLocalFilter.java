package nosi.core.filter;

import java.io.IOException;

import jakarta.servlet.*;
import jakarta.servlet.annotation.WebFilter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import nosi.base.ActiveRecord.HibernateUtils;
import nosi.core.webapp.Igrp;
import nosi.core.webapp.security.Permission;

/**
 * @author Marcel Iekiny 
 * 05 Oct 2018
 */
@WebFilter
public class ThreadLocalFilter implements Filter {

	private static final Logger LOG = LoggerFactory.getLogger(ThreadLocalFilter.class);

	public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
			 Igrp.set();
	      try {
	    	// pass the request along the filter chain... EncodingFilter,AuthenticationFilter...   	
	        chain.doFilter(request, response);
	      } finally {
	    	  try {
	    		  closeCurrentSessions();
	    	  } finally {
	    		  try {
	    			  Igrp.remove();
	    		  } finally {
	    			  Permission.clearCache();
	    		  }
	    	  }
	      }
	}

	/** Never throws, so it cannot hide an exception thrown by the request itself. */
	private static void closeCurrentSessions() {
		try {
			HibernateUtils.closeCurrentSessions(currentRoute());
		} catch (Exception | LinkageError e) { // LinkageError: HibernateUtils could not be initialized
			LOG.error("Could not close the Hibernate sessions of the request", e);
		}
	}

	/** app/page/action that ran in this request, or null if unknown. Never throws. */
	private static String currentRoute() {
		try {
			final Igrp igrp = Igrp.getInstance();
			return igrp == null ? null : igrp.getCurrentRoute();
		} catch (RuntimeException e) {
			return null;
		}
	}

}
