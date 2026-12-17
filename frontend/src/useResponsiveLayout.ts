import { useEffect, useState } from 'react'

const mobileQuery = '(width < 48rem)'
const sidebarQuery = '(min-width: 56rem)'
const desktopQuery = '(min-width: 64rem)'

function matches(query: string) {
  return typeof window !== 'undefined' && window.matchMedia(query).matches
}

export function useResponsiveLayout() {
  const [desktopSidebarOpen, setDesktopSidebarOpen] = useState(true)
  const [desktopPanelOpen, setDesktopPanelOpen] = useState(() =>
    typeof window === 'undefined' ? false : window.innerWidth >= 1280
  )
  const [isMobile, setIsMobile] = useState(() => matches(mobileQuery))
  const [isDesktop, setIsDesktop] = useState(() => matches(desktopQuery))
  const [canPinSidebar, setCanPinSidebar] = useState(() => matches(sidebarQuery))

  useEffect(() => {
    const mobile = window.matchMedia(mobileQuery)
    const sidebar = window.matchMedia(sidebarQuery)
    const desktop = window.matchMedia(desktopQuery)
    const syncMobile = () => setIsMobile(mobile.matches)
    const syncSidebar = () => setCanPinSidebar(sidebar.matches)
    const syncDesktop = () => {
      setIsDesktop(desktop.matches)
      if (!desktop.matches) setDesktopPanelOpen(false)
    }
    mobile.addEventListener('change', syncMobile)
    sidebar.addEventListener('change', syncSidebar)
    desktop.addEventListener('change', syncDesktop)
    return () => {
      mobile.removeEventListener('change', syncMobile)
      sidebar.removeEventListener('change', syncSidebar)
      desktop.removeEventListener('change', syncDesktop)
    }
  }, [])

  return {
    desktopSidebarOpen, setDesktopSidebarOpen, desktopPanelOpen, setDesktopPanelOpen,
    isMobile, isDesktop, canPinSidebar,
  }
}
